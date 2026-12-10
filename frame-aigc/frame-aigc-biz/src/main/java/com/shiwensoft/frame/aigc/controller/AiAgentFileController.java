package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** 当前登录用户的超级模式输出文件。 */
@RestController
@RequestMapping("/chat/agent/files")
@RequiredArgsConstructor
public class AiAgentFileController {

	private final AgentExecutionFacade agentExecutionFacade;

	@GetMapping("/download")
	public ResponseEntity<byte[]> download(@RequestParam String path) throws Exception {
		byte[] content = agentExecutionFacade.download(path);
		String filename = path.substring(path.lastIndexOf('/') + 1);
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.header("X-Content-Type-Options", "nosniff")
			.contentLength(content.length).body(content);
	}
}
