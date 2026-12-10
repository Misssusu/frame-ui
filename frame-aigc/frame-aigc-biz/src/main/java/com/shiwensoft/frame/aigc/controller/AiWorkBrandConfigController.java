package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AiWorkBrandConfigDTO;
import com.shiwensoft.frame.aigc.service.AiWorkBrandConfigService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 全租户共用的桌面品牌配置；公开读取，保存需品牌编辑权限。 */
@RestController
@RequestMapping("/ai-work-brand")
@Tag(name = "桌面品牌配置")
@RequiredArgsConstructor
public class AiWorkBrandConfigController {

	private final AiWorkBrandConfigService service;

	/**
	 * 登录前读取全局品牌，未保存时由客户端使用本地默认值。
	 * @return 配置记录；无记录时 data 为 null
	 */
	@Operation(summary = "读取全局桌面品牌配置")
	@Inner(false)
	@GetMapping
	public R<AiWorkBrandConfigDTO> getConfig() {
		return R.ok(service.getConfig());
	}

	/**
	 * 保存全租户共用的品牌，保留可选字段留空语义。
	 * @param config 经过必填、长度和地址格式校验的配置
	 * @return 保存成功结果
	 */
	@Operation(summary = "保存全局桌面品牌配置")
	@SysLog("修改 PigWork 全局品牌配置")
	@HasPermission("knowledge_ai_work_brand_edit")
	@PutMapping
	public R<Void> saveConfig(@Valid @RequestBody AiWorkBrandConfigDTO config) {
		service.saveConfig(config);
		return R.ok();
	}

}
