package com.shiwensoft.frame.aigc.support.attachment;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import feign.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SKILL_ATTACHMENT_CONTEXT;

/**
 * 管理 Skills 对话的会话级附件快照，并将附件安全写入当前执行器工作区。
 */
@Component
@RequiredArgsConstructor
public class SkillAttachmentWorkspaceService {

	/**
	 * Skills 工作区内存放会话附件的固定目录名称。
	 */
	public static final String ATTACHMENTS_DIRECTORY = "attachments";

	static final int MAX_ATTACHMENTS_PER_MESSAGE = 5;

	static final long MAX_FILE_BYTES = 20L * 1024 * 1024;

	static final long MAX_CONVERSATION_BYTES = 100L * 1024 * 1024;

	private static final Set<String> FILE_EXTENSIONS = Set.of("pdf", "doc", "docx", "xls", "xlsx", "ppt",
			"pptx", "txt", "md", "csv");

	private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "webp");

	private static final byte[] OLE2_MAGIC = new byte[] { (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
			(byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1 };

	private final AiChatRecordMapper recordMapper;

	private final RemoteFileService remoteFileService;

	private final SkillAttachmentAccessContext accessContext;

	private final PromptBuilder promptBuilder;

	/**
	 * 从持久化聊天记录恢复当前会话的附件清单。
	 * @param chatMessageDTO 当前聊天请求
	 * @return 会话附件快照
	 * @throws SkillAttachmentException 当前消息附件超限、附件字段非法或会话不属于当前用户时抛出
	 */
	public AttachmentSnapshot resolve(ChatMessageDTO chatMessageDTO) {
		ChatMessageDTO.ExtDetails currentDetails = chatMessageDTO.getExtDetails();
		validateCurrentAttachmentCount(currentDetails);

		List<AiChatRecordEntity> records = findConversationRecords(chatMessageDTO);
		LinkedHashMap<String, MutableAttachment> attachmentsBySource = new LinkedHashMap<>();
		for (AiChatRecordEntity record : records) {
			if (StrUtil.isBlank(record.getExtDetails())) {
				continue;
			}
			ChatMessageDTO.ExtDetails details = JSONUtil.toBean(record.getExtDetails(), ChatMessageDTO.ExtDetails.class);
			boolean current = Objects.equals(record.getRecordId(), chatMessageDTO.getMessageKey());
			addAttachments(attachmentsBySource, details.getFiles(), AttachmentKind.FILE, current);
			addAttachments(attachmentsBySource, details.getImages(), AttachmentKind.IMAGE, current);
		}

		if (records.stream().noneMatch(record -> Objects.equals(record.getRecordId(), chatMessageDTO.getMessageKey()))) {
			addAttachments(attachmentsBySource, currentDetails == null ? List.of() : currentDetails.getFiles(),
					AttachmentKind.FILE, true);
			addAttachments(attachmentsBySource, currentDetails == null ? List.of() : currentDetails.getImages(),
					AttachmentKind.IMAGE, true);
		}

		List<Attachment> attachments = assignRelativePaths(attachmentsBySource.values());
		return new AttachmentSnapshot(attachments);
	}

	/**
	 * 将附件快照写入指定执行器的 {@code workdir/attachments/}。
	 * @param workspace 执行器工作区
	 * @param snapshot 会话附件快照
	 * @return 已准备的附件工作区
	 * @throws SkillAttachmentException 工作区不可用、附件下载失败、内容不合法或容量超限时抛出
	 */
	public AttachmentWorkspace materialize(Path workspace, AttachmentSnapshot snapshot) {
		Path normalizedWorkspace = normalizeWorkspace(workspace);
		Path attachmentsDirectory = normalizedWorkspace.resolve(ATTACHMENTS_DIRECTORY).normalize();
		if (!attachmentsDirectory.startsWith(normalizedWorkspace)) {
			throw new SkillAttachmentException("附件目录超出 Skill 工作区");
		}

		try {
			deleteRecursively(attachmentsDirectory);
			Files.createDirectories(attachmentsDirectory);
		}
		catch (IOException exception) {
			throw new SkillAttachmentException("创建会话附件目录失败", exception);
		}

		try {
			transfer(snapshot, (relativePath, bytes) -> {
				Path target = normalizedWorkspace.resolve(relativePath).normalize();
				if (Files.isSymbolicLink(target.getParent())) {
					throw new SkillAttachmentException("附件目录不能是符号链接");
				}
				Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
			});
			return new AttachmentWorkspace(normalizedWorkspace, attachmentsDirectory, snapshot);
		}
		catch (SkillAttachmentException exception) {
			deleteQuietly(attachmentsDirectory);
			throw exception;
		}
		catch (IOException exception) {
			deleteQuietly(attachmentsDirectory);
			throw new SkillAttachmentException("写入会话附件失败", exception);
		}
	}

	/** 下载并逐个校验附件，交给目标写入器；不创建本地暂存文件。 */
	public void transfer(AttachmentSnapshot snapshot, AttachmentWriter writer) throws IOException {
		long conversationBytes = 0;
		for (Attachment attachment : snapshot.attachments()) {
			Path path = Path.of(attachment.relativePath()).normalize();
			if (path.isAbsolute() || !Path.of(ATTACHMENTS_DIRECTORY).equals(path.getParent())) {
				throw new SkillAttachmentException("附件路径超出会话附件目录: " + attachment.originalName());
			}
			byte[] bytes = download(attachment);
			conversationBytes += bytes.length;
			if (conversationBytes > MAX_CONVERSATION_BYTES) {
				throw new SkillAttachmentException("会话附件累计不能超过 100 MB");
			}
			validateContent(attachment, bytes);
			writer.write(path.toString(), bytes);
		}
	}

	@FunctionalInterface
	public interface AttachmentWriter {
		void write(String relativePath, byte[] bytes) throws IOException;
	}

	/**
	 * 渲染供模型识别当前会话附件的受管提示词。
	 *
	 * @param snapshot 会话附件快照，不可为 {@code null}
	 * @return 无附件时返回空字符串，否则返回提示词管理中渲染后的附件上下文
	 */
	public String renderPromptContext(AttachmentSnapshot snapshot) {
		if (snapshot == null || snapshot.isEmpty()) {
			return StrUtil.EMPTY;
		}
		List<String> currentAttachments = snapshot.attachments().stream()
			.filter(Attachment::current)
			.map(Attachment::relativePath)
			.toList();
		List<String> existingAttachments = snapshot.attachments().stream()
			.filter(attachment -> !attachment.current())
			.map(Attachment::relativePath)
			.toList();
		return promptBuilder.doRender(SKILL_ATTACHMENT_CONTEXT,
				Map.of("attachmentDirectory", ATTACHMENTS_DIRECTORY + StrUtil.SLASH,
						"currentAttachments", currentAttachments, "existingAttachments", existingAttachments));
	}

	private List<AiChatRecordEntity> findConversationRecords(ChatMessageDTO dto) {
		if (dto.getMessageKey() == null || StrUtil.isBlank(dto.getConversationId())) {
			return List.of();
		}
		AiChatRecordEntity currentRecord = recordMapper.selectById(dto.getMessageKey());
		if (currentRecord == null || !Objects.equals(currentRecord.getConversationId(), dto.getConversationId())) {
			throw new SkillAttachmentException("无法确认当前会话附件归属");
		}
		String username = accessContext.username();
		Long tenantId = accessContext.tenantId();
		if (StrUtil.isBlank(username) || !Objects.equals(currentRecord.getUsername(), username)
				|| !Objects.equals(currentRecord.getTenantId(), tenantId)) {
			throw new SkillAttachmentException("当前会话不属于登录用户");
		}
		return recordMapper.selectList(Wrappers.<AiChatRecordEntity>lambdaQuery()
				.eq(AiChatRecordEntity::getUsername, username)
				.eq(AiChatRecordEntity::getTenantId, tenantId)
				.eq(AiChatRecordEntity::getConversationId, currentRecord.getConversationId())
				.orderByAsc(AiChatRecordEntity::getCreateTime)
				.orderByAsc(AiChatRecordEntity::getRecordId));
	}

	private void validateCurrentAttachmentCount(ChatMessageDTO.ExtDetails details) {
		if (details == null) {
			return;
		}
		int count = CollUtil.size(details.getFiles()) + CollUtil.size(details.getImages());
		if (count > MAX_ATTACHMENTS_PER_MESSAGE) {
			throw new SkillAttachmentException("每条消息最多上传 5 个附件");
		}
	}

	private void addAttachments(LinkedHashMap<String, MutableAttachment> target, List<ChatMessageDTO.FileDTO> files,
			AttachmentKind kind, boolean current) {
		if (CollUtil.isEmpty(files)) {
			return;
		}
		for (ChatMessageDTO.FileDTO file : files) {
			if (file == null || StrUtil.isBlank(file.getName())) {
				throw new SkillAttachmentException("附件存储名称不能为空");
			}
			String originalName = sanitizeFileName(resolveOriginalName(file));
			String extension = FileUtil.extName(originalName).toLowerCase(Locale.ROOT);
			validateExtension(kind, extension, originalName);
			if (file.getSize() != null && file.getSize() > MAX_FILE_BYTES) {
				throw new SkillAttachmentException("附件“" + originalName + "”不能超过 20 MB");
			}
			String sourceKey = kind + StrUtil.COLON + file.getName();
			MutableAttachment existing = target.get(sourceKey);
			if (existing == null) {
				target.put(sourceKey, new MutableAttachment(kind, file.getName(), file.getUrl(), originalName,
						extension, current));
			}
			else if (current) {
				existing.current = true;
			}
		}
	}

	private List<Attachment> assignRelativePaths(Iterable<MutableAttachment> values) {
		Set<String> usedNames = new LinkedHashSet<>();
		List<Attachment> result = new ArrayList<>();
		for (MutableAttachment value : values) {
			String uniqueName = uniqueFileName(value.originalName, usedNames);
			String relativePath = ATTACHMENTS_DIRECTORY + StrUtil.SLASH + uniqueName;
			result.add(new Attachment(value.kind, value.storageName, value.url, value.originalName, value.extension,
					relativePath, value.current));
		}
		return List.copyOf(result);
	}

	private String uniqueFileName(String originalName, Set<String> usedNames) {
		if (usedNames.add(originalName)) {
			return originalName;
		}
		String extension = FileUtil.extName(originalName);
		String baseName = FileUtil.mainName(originalName);
		for (int index = 2; ; index++) {
			String candidate = StrUtil.isBlank(extension) ? StrUtil.format("{}-{}", baseName, index)
					: StrUtil.format("{}-{}.{}", baseName, index, extension);
			if (usedNames.add(candidate)) {
				return candidate;
			}
		}
	}

	private String resolveOriginalName(ChatMessageDTO.FileDTO file) {
		if (StrUtil.isNotBlank(file.getOriginalName())) {
			return file.getOriginalName();
		}
		String queryName = queryParameter(file.getUrl(), "originalFileName");
		if (StrUtil.isNotBlank(queryName)) {
			return queryName;
		}
		return StrUtil.blankToDefault(file.getName(), "attachment");
	}

	private String queryParameter(String url, String key) {
		if (StrUtil.isBlank(url)) {
			return null;
		}
		int queryIndex = url.indexOf('?');
		if (queryIndex < 0 || queryIndex == url.length() - 1) {
			return null;
		}
		for (String pair : url.substring(queryIndex + 1).split("&")) {
			int separator = pair.indexOf('=');
			if (separator > 0 && key.equals(pair.substring(0, separator))) {
				return URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8);
			}
		}
		return null;
	}

	private String sanitizeFileName(String value) {
		String decoded = StrUtil.nullToEmpty(value).replaceAll("[\\p{Cntrl}/\\\\]+", StrUtil.UNDERLINE).trim();
		String fileName;
		try {
			fileName = Path.of(decoded).getFileName().toString();
		}
		catch (Exception exception) {
			throw new SkillAttachmentException("附件文件名不合法");
		}
		if (StrUtil.isBlank(fileName) || StrUtil.DOT.equals(fileName) || StrUtil.DOUBLE_DOT.equals(fileName)) {
			throw new SkillAttachmentException("附件文件名不合法");
		}
		return StrUtil.subPre(fileName, 180);
	}

	private void validateExtension(AttachmentKind kind, String extension, String originalName) {
		Set<String> allowed = kind == AttachmentKind.IMAGE ? IMAGE_EXTENSIONS : FILE_EXTENSIONS;
		if (!allowed.contains(extension)) {
			throw new SkillAttachmentException("附件“" + originalName + "”的类型不受支持");
		}
	}

	private byte[] download(Attachment attachment) {
		try (Response response = remoteFileService.getAuthorizedFile(attachment.storageName())) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw new SkillAttachmentException("附件“" + attachment.originalName() + "”下载失败");
			}
			try (InputStream input = response.body().asInputStream()) {
				return readBounded(input, attachment.originalName());
			}
		}
		catch (SkillAttachmentException exception) {
			throw exception;
		}
		catch (Exception exception) {
			throw new SkillAttachmentException("附件“" + attachment.originalName() + "”写入会话工作区失败",
					exception);
		}
	}

	private byte[] readBounded(InputStream input, String originalName) throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream(8192);
		byte[] buffer = new byte[8192];
		int read;
		while ((read = input.read(buffer)) != -1) {
			if ((long) output.size() + read > MAX_FILE_BYTES) {
				throw new SkillAttachmentException("附件“" + originalName + "”不能超过 20 MB");
			}
			output.write(buffer, 0, read);
		}
		return output.toByteArray();
	}

	private void validateContent(Attachment attachment, byte[] bytes) {
		if (ArrayUtil.isEmpty(bytes)) {
			throw formatMismatch(attachment);
		}
		boolean valid = switch (attachment.extension()) {
			case "png" -> startsWith(bytes, new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47 })
					&& isReadableImage(bytes);
			case "jpg", "jpeg" -> startsWith(bytes, new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF })
					&& isReadableImage(bytes);
			case "webp" -> isWebp(bytes);
			case "pdf" -> startsWith(bytes, "%PDF".getBytes(StandardCharsets.US_ASCII));
			case "doc", "xls", "ppt" -> startsWith(bytes, OLE2_MAGIC);
			case "docx" -> hasZipEntryPrefix(bytes, "word/");
			case "xlsx" -> hasZipEntryPrefix(bytes, "xl/");
			case "pptx" -> hasZipEntryPrefix(bytes, "ppt/");
			case "txt", "md", "csv" -> isUtf8Text(bytes);
			default -> false;
		};
		if (!valid) {
			throw formatMismatch(attachment);
		}
	}

	private boolean startsWith(byte[] bytes, byte[] prefix) {
		if (bytes.length < prefix.length) {
			return false;
		}
		for (int index = 0; index < prefix.length; index++) {
			if (bytes[index] != prefix[index]) {
				return false;
			}
		}
		return true;
	}

	private boolean isReadableImage(byte[] bytes) {
		try {
			return ImageIO.read(new ByteArrayInputStream(bytes)) != null;
		}
		catch (IOException exception) {
			return false;
		}
	}

	private boolean isWebp(byte[] bytes) {
		return bytes.length >= 12 && startsWith(bytes, "RIFF".getBytes(StandardCharsets.US_ASCII))
				&& new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
	}

	private boolean hasZipEntryPrefix(byte[] bytes, String prefix) {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				if (entry.getName().startsWith(prefix)) {
					return true;
				}
			}
			return false;
		}
		catch (IOException exception) {
			return false;
		}
	}

	private boolean isUtf8Text(byte[] bytes) {
		try {
			StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(bytes));
			return true;
		}
		catch (CharacterCodingException exception) {
			return false;
		}
	}

	private SkillAttachmentException formatMismatch(Attachment attachment) {
		return new SkillAttachmentException("附件“" + attachment.originalName() + "”的实际内容与文件类型不匹配");
	}

	private Path normalizeWorkspace(Path workspace) {
		if (workspace == null) {
			throw new SkillAttachmentException("Skill 工作区不能为空");
		}
		try {
			Path normalized = workspace.toAbsolutePath().normalize();
			Files.createDirectories(normalized);
			if (Files.isSymbolicLink(normalized)) {
				throw new SkillAttachmentException("Skill 工作区不能是符号链接");
			}
			return normalized.toRealPath(LinkOption.NOFOLLOW_LINKS);
		}
		catch (IOException exception) {
			throw new SkillAttachmentException("Skill 工作区不可用", exception);
		}
	}

	private void deleteQuietly(Path path) {
		try {
			deleteRecursively(path);
		}
		catch (IOException ignored) {
			// 清理失败不覆盖原始附件错误。
		}
	}

	private void deleteRecursively(Path path) throws IOException {
		if (path == null || Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
			return;
		}
		try (var paths = Files.walk(path)) {
			for (Path current : paths.sorted(Comparator.reverseOrder()).toList()) {
				Files.deleteIfExists(current);
			}
		}
	}

	/**
	 * Skills 会话附件分类。
	 */
	public enum AttachmentKind {
		/**
		 * 可解析的文档附件。
		 */
		FILE,
		/**
		 * 交给视觉模型处理的图片附件。
		 */
		IMAGE
	}

	/**
	 * 会话附件的可信服务端描述。
	 *
	 * @param kind 附件分类
	 * @param storageName 文件服务中的存储名称
	 * @param url 前端展示使用的文件地址
	 * @param originalName 用户上传时的原始文件名
	 * @param extension 已校验的小写扩展名
	 * @param relativePath 工作区内的相对路径
	 * @param current 是否为当前消息新增附件
	 */
	public record Attachment(AttachmentKind kind, String storageName, String url, String originalName,
				String extension, String relativePath, boolean current) {
	}

	/**
	 * 当前 Skills 会话可见附件的不可变快照。
	 *
	 * @param attachments 按会话时间排序并完成路径去重的附件
	 */
	public record AttachmentSnapshot(List<Attachment> attachments) {

		/**
		 * 复制附件列表，避免调用方后续修改会话快照。
		 *
		 * @param attachments 附件列表；为 {@code null} 时按空列表处理
		 */
		public AttachmentSnapshot {
			attachments = attachments == null ? List.of() : List.copyOf(attachments);
		}

		/**
		 * 创建空附件快照。
		 *
		 * @return 不包含附件的快照
		 */
		public static AttachmentSnapshot empty() {
			return new AttachmentSnapshot(List.of());
		}

		/**
		 * 判断快照是否没有附件。
		 *
		 * @return 没有附件时返回 {@code true}
		 */
		public boolean isEmpty() {
			return attachments.isEmpty();
		}
	}

	/**
	 * 已同步附件的 Skills 工作区。
	 *
	 * @param workspace 执行器工作区根目录
	 * @param attachmentsDirectory 附件目录
	 * @param snapshot 已同步的会话附件快照
	 */
	public record AttachmentWorkspace(Path workspace, Path attachmentsDirectory, AttachmentSnapshot snapshot) {
	}

	private static final class MutableAttachment {

		private final AttachmentKind kind;

		private final String storageName;

		private final String url;

		private final String originalName;

		private final String extension;

		private boolean current;

		private MutableAttachment(AttachmentKind kind, String storageName, String url, String originalName,
				String extension, boolean current) {
			this.kind = kind;
			this.storageName = storageName;
			this.url = url;
			this.originalName = originalName;
			this.extension = extension;
			this.current = current;
		}
	}

}
