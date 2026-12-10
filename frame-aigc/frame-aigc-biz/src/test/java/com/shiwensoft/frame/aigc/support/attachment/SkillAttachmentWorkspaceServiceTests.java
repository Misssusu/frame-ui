package com.shiwensoft.frame.aigc.support.attachment;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillAttachmentWorkspaceServiceTests {

	@Mock
	private AiChatRecordMapper recordMapper;

	@Mock
	private RemoteFileService remoteFileService;

	@Mock
	private SkillAttachmentAccessContext accessContext;

	@Mock
	private PromptBuilder promptBuilder;

	@TempDir
	Path workspace;

	@BeforeEach
	void setUp() {
		when(accessContext.username()).thenReturn("tester");
		when(accessContext.tenantId()).thenReturn(1L);
	}

	@Test
	void restoresConversationAttachmentsAndKeepsCollisionSafePaths() {
		SkillAttachmentWorkspaceService service = service();
		AiChatRecordEntity first = record(1L, fileDetails("stored-1", "../../资料.txt", 10L));
		AiChatRecordEntity current = record(2L, fileDetails("stored-2", "../../资料.txt", 12L));
		when(recordMapper.selectById(2L)).thenReturn(current);
		when(recordMapper.selectList(any(Wrapper.class))).thenReturn(List.of(first, current));
		when(promptBuilder.doRender(any(), any())).thenReturn("已渲染附件上下文");

		AttachmentSnapshot snapshot = service.resolve(message(2L, current.getExtDetails()));

		assertThat(snapshot.attachments()).extracting(attachment -> attachment.relativePath())
			.containsExactly("attachments/.._.._资料.txt", "attachments/.._.._资料-2.txt");
		assertThat(snapshot.attachments()).extracting(attachment -> attachment.current())
			.containsExactly(false, true);
		assertThat(service.renderPromptContext(snapshot)).isEqualTo("已渲染附件上下文");
	}

	@Test
	void materializesValidatedFilesInsideAttachmentDirectory() throws Exception {
		SkillAttachmentWorkspaceService service = service();
		AiChatRecordEntity current = record(2L, fileDetails("stored-2", "需求.md", 12L));
		when(recordMapper.selectById(2L)).thenReturn(current);
		when(recordMapper.selectList(any(Wrapper.class))).thenReturn(List.of(current));
		when(remoteFileService.getAuthorizedFile("stored-2"))
			.thenReturn(response("# 需求".getBytes(StandardCharsets.UTF_8)));

		AttachmentSnapshot snapshot = service.resolve(message(2L, current.getExtDetails()));
		service.materialize(workspace, snapshot);

		assertThat(workspace.resolve("attachments/需求.md")).hasContent("# 需求");
	}

	@Test
	void rejectsMismatchedFileContentAndRemovesPartialWorkspace() throws Exception {
		SkillAttachmentWorkspaceService service = service();
		AiChatRecordEntity current = record(2L, fileDetails("stored-pdf", "合同.pdf", 12L));
		when(recordMapper.selectById(2L)).thenReturn(current);
		when(recordMapper.selectList(any(Wrapper.class))).thenReturn(List.of(current));
		when(remoteFileService.getAuthorizedFile("stored-pdf"))
			.thenReturn(response("not-a-pdf".getBytes(StandardCharsets.UTF_8)));

		AttachmentSnapshot snapshot = service.resolve(message(2L, current.getExtDetails()));

		assertThatThrownBy(() -> service.materialize(workspace, snapshot))
			.isInstanceOf(SkillAttachmentException.class)
			.hasMessageContaining("合同.pdf")
			.hasMessageContaining("实际内容");
		assertThat(Files.exists(workspace.resolve("attachments"))).isFalse();
	}

	@Test
	void rejectsConversationOwnedByAnotherUser() {
		SkillAttachmentWorkspaceService service = service();
		AiChatRecordEntity current = record(2L, fileDetails("stored-2", "需求.md", 12L));
		current.setUsername("another-user");
		when(recordMapper.selectById(2L)).thenReturn(current);

		assertThatThrownBy(() -> service.resolve(message(2L, current.getExtDetails())))
			.isInstanceOf(SkillAttachmentException.class)
			.hasMessage("当前会话不属于登录用户");
	}

	private SkillAttachmentWorkspaceService service() {
		return new SkillAttachmentWorkspaceService(recordMapper, remoteFileService, accessContext, promptBuilder);
	}

	private ChatMessageDTO message(Long messageKey, String extDetails) {
		ChatMessageDTO dto = new ChatMessageDTO();
		dto.setMessageKey(messageKey);
		dto.setConversationId("conversation-1");
		dto.setExtDetails(cn.hutool.json.JSONUtil.toBean(extDetails, ChatMessageDTO.ExtDetails.class));
		return dto;
	}

	private AiChatRecordEntity record(Long id, ChatMessageDTO.ExtDetails details) {
		AiChatRecordEntity record = new AiChatRecordEntity();
		record.setRecordId(id);
		record.setConversationId("conversation-1");
		record.setUsername("tester");
		record.setTenantId(1L);
		record.setExtDetails(cn.hutool.json.JSONUtil.toJsonStr(details));
		return record;
	}

	private ChatMessageDTO.ExtDetails fileDetails(String storageName, String originalName, Long size) {
		ChatMessageDTO.FileDTO file = new ChatMessageDTO.FileDTO();
		file.setName(storageName);
		file.setOriginalName(originalName);
		file.setUrl("/admin/sys-file/oss/file?fileName=" + storageName);
		file.setSize(size);
		ChatMessageDTO.ExtDetails details = new ChatMessageDTO.ExtDetails();
		details.setFiles(List.of(file));
		return details;
	}

	private Response response(byte[] bytes) {
		Request request = Request.create(Request.HttpMethod.GET, "http://localhost/file", Map.of(), null,
				StandardCharsets.UTF_8);
		return Response.builder()
			.status(200)
			.reason("OK")
			.request(request)
			.body(bytes)
			.build();
	}

}
