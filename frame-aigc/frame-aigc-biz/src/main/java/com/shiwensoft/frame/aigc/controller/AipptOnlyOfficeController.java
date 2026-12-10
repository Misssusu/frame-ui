package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AipptOnlyOfficeCallbackDTO;
import com.shiwensoft.frame.aigc.service.AipptDocumentService;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentContent;
import com.shiwensoft.frame.aigc.vo.AipptOnlyOfficeCallbackResultVO;
import com.shiwensoft.frame.common.security.annotation.Inner;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@Inner(value = false)
@RestController
@RequiredArgsConstructor
@RequestMapping("/aippt/onlyoffice")
public class AipptOnlyOfficeController {
	private final AipptDocumentService documentService;

	@GetMapping("/document/{key}")
	public ResponseEntity<byte[]> document(@PathVariable String key) {
		AipptDocumentContent content = documentService.publicDownload(key);
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(content.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
				.filename(content.filename(), StandardCharsets.UTF_8).build().toString())
			.body(content.bytes());
	}

	@PostMapping("/callback/{projectId}")
	public AipptOnlyOfficeCallbackResultVO callback(@PathVariable Long projectId,
			@RequestBody AipptOnlyOfficeCallbackDTO callback) {
		return documentService.callback(projectId, callback);
	}
}
