package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 演示文稿模板信息
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿模板信息")
public class AipptTemplateVO {

	/** 模板ID */
	@Schema(description = "模板ID")
	private Long id;

	/** 模板名称 */
	@Schema(description = "模板名称")
	private String name;

	/** 模板编码 */
	@Schema(description = "模板编码")
	private String code;

	/** 封面地址 */
	@Schema(description = "封面地址")
	private String coverUrl;

	/** 模板文件地址 */
	@Schema(description = "模板文件地址")
	private String fileUrl;

	/** 模板版本 */
	@Schema(description = "模板版本")
	private Integer templateVersion;

	/** 版式数量 */
	@Schema(description = "版式数量")
	private Integer layoutCount;

	/** 模板文件校验值 */
	@Schema(description = "模板文件校验值")
	private String checksum;

	/** 版式清单 */
	@Schema(description = "版式清单")
	private AipptTemplateManifestVO manifest;

	/** 状态 */
	@Schema(description = "状态（0-停用，1-启用）")
	private String status;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

	/** 模板描述 */
	@Schema(description = "模板描述")
	private String description;

	/** 是否内置 */
	@Schema(description = "是否内置（0-否，1-是）")
	private String builtIn;

	/** 创建人 */
	@Schema(description = "创建人")
	private String createBy;

	/** 修改人 */
	@Schema(description = "修改人")
	private String updateBy;

	/** 创建时间 */
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/** 修改时间 */
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

}
