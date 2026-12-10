package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 标书项目信息
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书项目信息")
public class AiTenderProjectVO {

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long id;

	/** 项目名称 */
	@Schema(description = "项目名称")
	private String projectName;

	/** 项目类型 */
	@Schema(description = "项目类型")
	private AiTenderProjectTypeEnum projectType;

	/** 项目所有者用户ID */
	@Schema(description = "项目所有者用户ID")
	private Long ownerId;

	/** 项目所属部门ID */
	@Schema(description = "项目所属部门ID")
	private Long deptId;

	/** 项目状态 */
	@Schema(description = "项目状态")
	private AiTenderProjectStatusEnum status;

	/** 生成模型名称 */
	@Schema(description = "生成模型名称")
	private String modelName;

	/** 是否为新生成正文自动配图 */
	@Schema(description = "是否为新生成正文自动配图")
	private Boolean autoIllustration;

	/** 招标文件解读内容 */
	@Schema(description = "招标文件解读内容")
	private String interpretationContent;

	/** 失败原因 */
	@Schema(description = "失败原因")
	private String errorMessage;

	/** 招标文件版本 */
	@Schema(description = "招标文件版本")
	private Integer sourceVersion;

	/** 招标要求版本 */
	@Schema(description = "招标要求版本")
	private Integer requirementsVersion;

	/** 标书大纲版本 */
	@Schema(description = "标书大纲版本")
	private Integer outlineVersion;

	/** 标书文档版本 */
	@Schema(description = "标书文档版本")
	private Integer documentVersion;

	/** 项目乐观锁版本 */
	@Schema(description = "项目乐观锁版本")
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
