package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.ChatRiskConfigDTO;
import com.shiwensoft.frame.aigc.dto.ChatRiskPreviewDTO;
import com.shiwensoft.frame.aigc.dto.ChatRiskPreviewResult;
import com.shiwensoft.frame.aigc.support.chatrisk.ChatRiskConfigService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/aiRisk")
@Tag(name = "聊天风控配置")
public class AiChatRiskConfigController {

	private final ChatRiskConfigService service;

	/** 仅处理本 Controller 的状态异常，避免全局兜底将业务冲突转换成 500。 */
	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<R<Void>> handleStatus(ResponseStatusException exception) {
		return ResponseEntity.status(exception.getStatusCode()).body(R.failed(exception.getReason()));
	}

	@GetMapping
	@HasPermission("knowledge_aiRisk_view")
	@Operation(summary = "读取当前租户聊天风控配置")
	public R<ChatRiskConfigDTO> current() {
		return R.ok(service.current());
	}

	@PutMapping
	@HasPermission("knowledge_aiRisk_edit")
	@SysLog("保存聊天风控配置")
	@Operation(summary = "保存当前租户聊天风控配置")
	public R<ChatRiskConfigDTO> save(@Valid @RequestBody ChatRiskConfigDTO config) {
		return R.ok(service.save(config));
	}

	@PostMapping("/preview")
	@HasPermission("knowledge_aiRisk_view")
	@Operation(summary = "模拟聊天风控，不调用模型")
	public R<ChatRiskPreviewResult> preview(@Valid @RequestBody ChatRiskPreviewDTO request) {
		return R.ok(service.preview(request));
	}

}
