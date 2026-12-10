package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AipptOutlineGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptRequirementFileParseDTO;
import com.shiwensoft.frame.aigc.dto.AipptSlidesGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.service.AipptGenerateService;
import com.shiwensoft.frame.aigc.service.AipptRequirementFileService;
import com.shiwensoft.frame.aigc.vo.AipptRequirementFileVO;
import com.shiwensoft.frame.aigc.vo.AipptSseEvent;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.component.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * AI 演示文稿流式生成接口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aippt/generate")
@Tag(description = "aipptGenerate", name = "AI 演示文稿生成")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AipptGenerateController {

	private final AipptGenerateService generateService;
	private final AipptRequirementFileService requirementFileService;
	private final PermissionService permissionService;

	@PostMapping("/requirement-file/parse")
	@HasPermission({ "knowledge_aippt_add", "knowledge_aippt_edit" })
	@Operation(summary = "解析演示文稿需求文件")
	public R<AipptRequirementFileVO> parseRequirementFile(@Valid @RequestBody AipptRequirementFileParseDTO dto) {
		return R.ok(requirementFileService.parse(dto));
	}

	@PostMapping(value = "/outline/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	@HasPermission({ "knowledge_aippt_add", "knowledge_aippt_edit" })
	@Operation(summary = "流式生成演示文稿大纲")
	public Flux<ServerSentEvent<AipptSseEvent<?>>> generateOutline(
			@Valid @RequestBody AipptOutlineGenerateDTO dto) {
		requirePermission(dto.getProjectId() == null ? "knowledge_aippt_add" : "knowledge_aippt_edit");
		return generateService.generateOutline(dto);
	}

	@PostMapping(value = "/slides/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "流式生成演示文稿幻灯片")
	public Flux<ServerSentEvent<AipptSseEvent<?>>> generateSlides(
			@Valid @RequestBody AipptSlidesGenerateDTO dto) {
		return generateService.generateSlides(dto);
	}

	@PostMapping("/project/{id}/visual")
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "重生成单页主可视化")
	public Mono<R<?>> regenerateVisual(@PathVariable Long id, @Valid @RequestBody AipptVisualRegenerateDTO dto) {
		dto.setProjectId(id);
		return generateService.regenerateVisual(dto).map(R::ok);
	}

	private void requirePermission(String permission) {
		if (!permissionService.hasPermission(permission)) {
			throw new AccessDeniedException("无权执行演示文稿生成操作");
		}
	}

}
