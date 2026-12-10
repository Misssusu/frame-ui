package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 演示文稿项目信息
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿项目信息")
public class AipptProjectVO {

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long id;

	/** 项目所有者用户ID */
	@Schema(description = "项目所有者用户ID")
	private Long ownerId;

	@Schema(description = "项目所属部门ID")
	private Long deptId;

	@Schema(description = "创建人显示名称")
	private String creatorName;

	@Schema(description = "所属部门显示名称")
	private String deptName;

	/** 项目标题 */
	@Schema(description = "项目标题")
	private String title;

	/** 封面地址 */
	@Schema(description = "封面地址")
	private String coverUrl;

	/** 项目状态 */
	@Schema(description = "项目状态")
	private AipptProjectStatusEnum status;

	/** 演示主题 */
	@Schema(description = "演示主题")
	private String topic;

	/** 补充说明 */
	@Schema(description = "补充说明")
	private String supplement;

	private String requirementFileName;

	private String requirementFileUrl;

	private String requirementFileContent;

	/** 演示文稿大纲 */
	@Schema(description = "演示文稿大纲")
	private AipptOutlineVO outline;

	/** 幻灯片内容（JSON） */
	@Schema(description = "幻灯片内容（JSON）")
	private String slidesContent;

	@Schema(description = "ONLYOFFICE 当前 PPTX 文件地址")
	private String documentUrl;

	@Schema(description = "ONLYOFFICE 当前文档键")
	private String documentKey;

	/** 内容语言 */
	@Schema(description = "内容语言（zh-CN、en）")
	private String language;

	/** 内容风格 */
	@Schema(description = "内容风格")
	private AipptContentStyleEnum contentStyle;

	/** 参考正文页数 */
	@Schema(description = "参考正文页数")
	private Integer contentPageCount;

	/** 生成模型名称 */
	@Schema(description = "生成模型名称")
	private String modelName;

	/** 模板ID */
	@Schema(description = "模板ID")
	private Long templateId;

	/** 模板版本 */
	@Schema(description = "模板版本")
	private Integer templateVersion;

	@Schema(description = "项目版本")
	private Integer projectVersion;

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
