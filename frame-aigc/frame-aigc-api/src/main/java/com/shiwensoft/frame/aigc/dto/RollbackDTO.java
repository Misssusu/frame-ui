package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 提示词版本回滚 DTO
 *
 * @author frame
 * @date 2025-12-13
 */
@Data
@Schema(description = "提示词版本回滚请求")
public class RollbackDTO {

	/**
	 * 模板ID
	 */
	@Schema(description = "模板ID")
	private Long templateId;

	/**
	 * 目标版本号
	 */
	@Schema(description = "目标版本号")
	private Integer targetVersion;

	/**
	 * 回滚说明
	 */
	@Schema(description = "回滚说明")
	private String changeDescription;
}
