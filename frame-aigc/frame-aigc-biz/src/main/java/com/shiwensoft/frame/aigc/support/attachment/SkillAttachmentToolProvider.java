package com.shiwensoft.frame.aigc.support.attachment;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.Attachment;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentKind;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentWorkspace;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.service.tool.ToolExecutor;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.service.tool.ToolProviderRequest;
import dev.langchain4j.service.tool.ToolProviderResult;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SKILL_ATTACHMENT_IMAGE_ANALYSIS;

/**
 * 为普通 Tool Skill 提供受限的会话附件列举、文档解析和图片理解能力。
 */
public class SkillAttachmentToolProvider implements ToolProvider {

	private static final int MAX_TOOL_RESULT_CHARS = 100_000;

	private static final TextDocumentParser TEXT_PARSER = new TextDocumentParser();

	private static final ApachePdfBoxDocumentParser PDF_PARSER = new ApachePdfBoxDocumentParser();

	private static final ApachePoiDocumentParser OFFICE_PARSER = new ApachePoiDocumentParser();

	private final ModelProvider modelProvider;

	private final AttachmentWorkspace attachmentWorkspace;

	private final PromptBuilder promptBuilder;

	/**
	 * 创建限定在指定会话工作区内的附件工具提供器。
	 *
	 * @param modelProvider 模型提供器
	 * @param attachmentWorkspace 已完成附件同步的工作区
	 * @param promptBuilder 受管提示词渲染器
	 */
	public SkillAttachmentToolProvider(ModelProvider modelProvider, AttachmentWorkspace attachmentWorkspace,
			PromptBuilder promptBuilder) {
		this.modelProvider = modelProvider;
		this.attachmentWorkspace = attachmentWorkspace;
		this.promptBuilder = promptBuilder;
	}

	/**
	 * 提供附件列举和读取工具，所有路径均限制在当前会话附件快照内。
	 *
	 * @param request 当前工具提供请求
	 * @return 附件工具规范及执行器
	 * @throws SkillAttachmentException 工具读取了未授权路径或附件解析失败时抛出
	 */
	@Override
	public ToolProviderResult provideTools(ToolProviderRequest request) {
		ToolSpecification listSpecification = ToolSpecification.builder()
			.name("list_skill_attachments")
			.description("列出当前会话工作区 attachments/ 下可供 Skill 处理的全部附件路径。")
			.parameters(JsonObjectSchema.builder().build())
			.build();
		ToolExecutor listExecutor = (toolRequest, memoryId) -> listAttachments();

		JsonObjectSchema readParameters = JsonObjectSchema.builder()
			.addProperty("path", JsonStringSchema.builder()
				.description("附件相对路径，必须来自 list_skill_attachments，例如 attachments/report.pdf")
				.build())
			.addProperty("instruction", JsonStringSchema.builder()
				.description("希望从附件中提取或分析的内容；读取图片时应明确视觉分析目标")
				.build())
			.required("path")
			.build();
		ToolSpecification readSpecification = ToolSpecification.builder()
			.name("read_skill_attachment")
			.description("读取会话附件。文本、PDF 和 Office 文件返回解析文本；图片交给视觉模型按 instruction 分析。")
			.parameters(readParameters)
			.build();
		ToolExecutor readExecutor = (toolRequest, memoryId) -> {
			var arguments = JSONUtil.parseObj(toolRequest.arguments());
			return readAttachment(arguments.getStr("path"), arguments.getStr("instruction"));
		};

		return ToolProviderResult.builder()
			.add(listSpecification, listExecutor)
			.add(readSpecification, readExecutor)
			.build();
	}

	private String listAttachments() {
		List<Attachment> attachments = attachmentWorkspace.snapshot().attachments();
		if (attachments.isEmpty()) {
			return "当前会话没有附件";
		}
		return attachments.stream()
			.map(attachment -> StrUtil.format("{} ({})", attachment.relativePath(),
					attachment.kind() == AttachmentKind.IMAGE ? "图片" : "文件"))
			.collect(java.util.stream.Collectors.joining(StrUtil.LF));
	}

	private String readAttachment(String relativePath, String instruction) {
		Attachment attachment = findAttachment(relativePath);
		Path path = resolveAttachmentPath(attachment);
		try {
			if (attachment.kind() == AttachmentKind.IMAGE) {
				return analyzeImage(path, attachment, instruction);
			}
			try (InputStream input = Files.newInputStream(path)) {
				Document document = parseDocument(attachment.extension(), input);
				String content = StrUtil.nullToEmpty(document.text());
				if (content.length() <= MAX_TOOL_RESULT_CHARS) {
					return content;
					}
					return StrUtil.subPre(content, MAX_TOOL_RESULT_CHARS)
							+ StrUtil.LF + StrUtil.LF + "[附件内容已截断，请缩小问题范围后再次读取]";
			}
		}
		catch (SkillAttachmentException exception) {
			throw exception;
		}
		catch (Exception exception) {
			throw new SkillAttachmentException("读取附件“" + attachment.originalName() + "”失败", exception);
		}
	}

	private Attachment findAttachment(String relativePath) {
		if (StrUtil.isBlank(relativePath)) {
			throw new SkillAttachmentException("附件路径不能为空");
		}
		return attachmentWorkspace.snapshot().attachments().stream()
			.filter(attachment -> attachment.relativePath().equals(relativePath)
					|| attachment.originalName().equals(relativePath))
			.findFirst()
			.orElseThrow(() -> new SkillAttachmentException("附件不在当前会话工作区: " + relativePath));
	}

	private Path resolveAttachmentPath(Attachment attachment) {
		Path workspace = attachmentWorkspace.workspace().toAbsolutePath().normalize();
		Path attachmentsDirectory = attachmentWorkspace.attachmentsDirectory().toAbsolutePath().normalize();
		Path path = workspace.resolve(attachment.relativePath()).normalize();
		if (!path.startsWith(attachmentsDirectory) || Files.isSymbolicLink(path)
				|| Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
			throw new SkillAttachmentException("附件路径无效: " + attachment.relativePath());
		}
		return path;
	}

	private Document parseDocument(String extension, InputStream input) {
		return switch (extension.toLowerCase(Locale.ROOT)) {
			case "txt", "md", "csv" -> TEXT_PARSER.parse(input);
			case "pdf" -> PDF_PARSER.parse(input);
			case "doc", "docx", "xls", "xlsx", "ppt", "pptx" -> OFFICE_PARSER.parse(input);
			default -> throw new SkillAttachmentException("附件类型不支持解析: " + extension);
		};
	}

	private String analyzeImage(Path path, Attachment attachment, String instruction) throws IOException {
		byte[] bytes = Files.readAllBytes(path);
		String prompt = promptBuilder.doRender(SKILL_ATTACHMENT_IMAGE_ANALYSIS,
				Map.of("instruction", StrUtil.nullToEmpty(instruction)));
		String mediaType = switch (attachment.extension().toLowerCase(Locale.ROOT)) {
			case "jpg", "jpeg" -> "image/jpeg";
			case "webp" -> "image/webp";
			default -> "image/png";
		};
		UserMessage message = UserMessage.from(TextContent.from(prompt),
				ImageContent.from(Base64.getEncoder().encodeToString(bytes), mediaType));
		ChatModel visionModel = modelProvider.getAiVisionAssistant().getKey();
		return visionModel.chat(message).aiMessage().text();
	}

}
