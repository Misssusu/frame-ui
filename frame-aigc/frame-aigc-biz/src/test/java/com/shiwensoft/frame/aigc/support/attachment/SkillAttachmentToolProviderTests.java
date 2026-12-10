package com.shiwensoft.frame.aigc.support.attachment;

import cn.hutool.core.lang.Pair;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.Attachment;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentKind;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentWorkspace;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.tool.ToolProviderResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillAttachmentToolProviderTests {

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private PromptBuilder promptBuilder;

	@Mock
	private ChatModel visionModel;

	@TempDir
	Path workspace;

	@Test
	void listsAndReadsOnlySnapshotDocuments() throws Exception {
		Path attachmentsDirectory = Files.createDirectories(workspace.resolve("attachments"));
		Files.writeString(attachmentsDirectory.resolve("需求.md"), "# 需求");
		Attachment attachment = attachment(AttachmentKind.FILE, "需求.md");
		ToolProviderResult tools = provider(attachment).provideTools(null);

		String listing = tools.toolExecutorByName("list_skill_attachments")
			.execute(request("list_skill_attachments", "{}"), null);
		String content = tools.toolExecutorByName("read_skill_attachment")
			.execute(request("read_skill_attachment", "{\"path\":\"attachments/需求.md\"}"), null);

		assertThat(listing).contains("attachments/需求.md");
		assertThat(content).contains("# 需求");
		assertThatThrownBy(() -> tools.toolExecutorByName("read_skill_attachment")
			.execute(request("read_skill_attachment", "{\"path\":\"../../secret.txt\"}"), null))
			.isInstanceOf(SkillAttachmentException.class)
			.hasMessageContaining("当前会话工作区");
	}

	@Test
	void rendersManagedPromptBeforeAnalyzingImages() throws Exception {
		Path attachmentsDirectory = Files.createDirectories(workspace.resolve("attachments"));
		Files.write(attachmentsDirectory.resolve("示意.png"),
				new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47 });
		Attachment attachment = attachment(AttachmentKind.IMAGE, "示意.png");
		when(promptBuilder.doRender(eq("skill-attachment-image-analysis.ftl"), anyMap()))
			.thenReturn("受管图片分析提示词");
		when(modelProvider.getAiVisionAssistant()).thenReturn(new Pair<>(visionModel, null));
		when(visionModel.chat(any(dev.langchain4j.data.message.UserMessage.class)))
			.thenReturn(ChatResponse.builder().aiMessage(AiMessage.from("图片分析结果")).build());

		String result = provider(attachment).provideTools(null)
			.toolExecutorByName("read_skill_attachment")
			.execute(request("read_skill_attachment",
					"{\"path\":\"attachments/示意.png\",\"instruction\":\"提取标题\"}"), null);

		assertThat(result).isEqualTo("图片分析结果");
	}

	private SkillAttachmentToolProvider provider(Attachment attachment) {
		AttachmentSnapshot snapshot = new AttachmentSnapshot(List.of(attachment));
		AttachmentWorkspace attachmentWorkspace = new AttachmentWorkspace(workspace, workspace.resolve("attachments"),
				snapshot);
		return new SkillAttachmentToolProvider(modelProvider, attachmentWorkspace, promptBuilder);
	}

	private Attachment attachment(AttachmentKind kind, String originalName) {
		String relativePath = "attachments/" + originalName;
		String extension = originalName.substring(originalName.lastIndexOf('.') + 1);
		return new Attachment(kind, "stored-file", "/file", originalName, extension, relativePath, true);
	}

	private ToolExecutionRequest request(String name, String arguments) {
		return ToolExecutionRequest.builder().id("tool-1").name(name).arguments(arguments).build();
	}

}
