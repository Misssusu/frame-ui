package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentCreateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentImportResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadOriginalFile;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkspaceResponse;
import com.shiwensoft.frame.aigc.service.AiProofreadDocumentService;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * AI 审校文档工作区接口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiProofreadDocument")
@Tag(description = "aiProofreadDocument", name = "AI 审校文档工作区")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiProofreadDocumentController {

	private final AiProofreadDocumentService documentService;

	@PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@HasPermission("knowledge_proofreadJob_add")
	@Operation(summary = "导入 Word 文档并创建审校工作区")
	public R<AiProofreadDocumentImportResponse> importDocument(@RequestPart("file") MultipartFile file) {
		return R.ok(documentService.importDocument(file));
	}

	@PostMapping
	@HasPermission("knowledge_proofreadJob_add")
	@Operation(summary = "从编辑器正文创建审校工作区")
	public R<AiProofreadDocumentImportResponse> createDocument(
			@RequestBody AiProofreadDocumentCreateRequest request) {
		return R.ok(documentService.createDocument(request));
	}

	@GetMapping("/{documentId}/workspace")
	@HasPermission("knowledge_proofreadJob_view")
	@Operation(summary = "获取审校工作区")
	public R<AiProofreadWorkspaceResponse> getWorkspace(@PathVariable Long documentId) {
		return R.ok(documentService.getWorkspace(documentId));
	}

	@PutMapping("/{documentId}/working-state")
	@HasPermission("knowledge_proofreadJob_edit")
	@Operation(summary = "保存正文工作副本与命中处理状态")
	public R<AiProofreadWorkingStateResponse> saveWorkingState(@PathVariable Long documentId,
			@RequestBody AiProofreadWorkingStateRequest request) {
		return R.ok(documentService.saveWorkingState(documentId, request));
	}

	@PostMapping("/{documentId}/rounds")
	@HasPermission("knowledge_proofreadJob_add")
	@Operation(summary = "从已保存工作副本创建独立审校轮次")
	public R<AiProofreadRoundResponse> startRound(@PathVariable Long documentId,
			@RequestBody AiProofreadRoundRequest request) {
		return R.ok(documentService.startRound(documentId, request));
	}

	@GetMapping("/{documentId}/original")
	@HasPermission("knowledge_proofreadJob_view")
	@NoEncrypt
	@Operation(summary = "下载只读原始文档")
	public ResponseEntity<byte[]> downloadOriginal(@PathVariable Long documentId) {
		AiProofreadOriginalFile originalFile = documentService.getOriginalFile(documentId);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(originalFile.contentType()))
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
						.filename(originalFile.filename(), StandardCharsets.UTF_8).build().toString())
				.body(originalFile.bytes());
	}
}
