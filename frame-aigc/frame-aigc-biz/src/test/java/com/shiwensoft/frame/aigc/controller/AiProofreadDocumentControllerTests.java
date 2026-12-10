package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AiProofreadLatestJobResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadOriginalFile;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentCreateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkspaceResponse;
import com.shiwensoft.frame.aigc.service.AiProofreadDocumentService;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiProofreadDocumentControllerTests {

	private final AiProofreadDocumentService documentService = mock(AiProofreadDocumentService.class);

	private final AiProofreadDocumentController controller = new AiProofreadDocumentController(documentService);

	@Test
	void shouldExposeLatestAndDisplayJobsInWorkspaceContract() {
		AiProofreadLatestJobResponse latestJob = new AiProofreadLatestJobResponse(12L, "3", 2, null,
				"模型超时", null);
		AiProofreadWorkspaceResponse workspace = new AiProofreadWorkspaceResponse(3L, "示例.docx",
				"<p data-proofread-block-id=\"b1\">正文</p>", true, latestJob, 11L);
		when(documentService.getWorkspace(3L)).thenReturn(workspace);

		R<AiProofreadWorkspaceResponse> response = controller.getWorkspace(3L);

		assertThat(response.getData().getLatestJob().getJobId()).isEqualTo(12L);
		assertThat(response.getData().getLatestJob().getJobStatus()).isEqualTo("3");
		assertThat(response.getData().getDisplayJobId()).isEqualTo(11L);
	}

	@Test
	void shouldReturnOriginalDocumentAsUtf8Attachment() throws NoSuchMethodException {
		byte[] bytes = "original".getBytes(StandardCharsets.UTF_8);
		when(documentService.getOriginalFile(3L))
				.thenReturn(new AiProofreadOriginalFile("审校原件.docx",
						"application/vnd.openxmlformats-officedocument.wordprocessingml.document", bytes));

		ResponseEntity<byte[]> response = controller.downloadOriginal(3L);

		assertThat(response.getBody()).isEqualTo(bytes);
		assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
				.contains("attachment", "filename*=UTF-8''");
		assertThat(AiProofreadDocumentController.class
				.getDeclaredMethod("downloadOriginal", Long.class)
				.isAnnotationPresent(NoEncrypt.class)).isTrue();
	}

	@Test
	void shouldProtectEveryDocumentWorkspaceEndpoint() throws NoSuchMethodException {
		assertPermission("importDocument", "knowledge_proofreadJob_add", MultipartFile.class);
		assertPermission("createDocument", "knowledge_proofreadJob_add", AiProofreadDocumentCreateRequest.class);
		assertPermission("getWorkspace", "knowledge_proofreadJob_view", Long.class);
		assertPermission("saveWorkingState", "knowledge_proofreadJob_edit", Long.class,
				AiProofreadWorkingStateRequest.class);
		assertPermission("startRound", "knowledge_proofreadJob_add", Long.class, AiProofreadRoundRequest.class);
		assertPermission("downloadOriginal", "knowledge_proofreadJob_view", Long.class);
	}

	private void assertPermission(String methodName, String permission, Class<?>... parameterTypes)
			throws NoSuchMethodException {
		HasPermission annotation = AiProofreadDocumentController.class.getDeclaredMethod(methodName, parameterTypes)
				.getAnnotation(HasPermission.class);
		assertThat(annotation).isNotNull();
		assertThat(annotation.value()).containsExactly(permission);
	}

}
