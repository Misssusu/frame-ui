package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderSourceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 标书源文件展示信息。
 */
@Data
@Schema(description = "AI 标书源文件展示信息")
public class AiTenderSourceVO {

	/** 源文件 ID */
	@Schema(description = "源文件 ID")
	private Long id;

	/** 项目 ID */
	@Schema(description = "项目 ID")
	private Long projectId;

	/** 源文件类型 */
	@Schema(description = "源文件类型")
	private AiTenderSourceTypeEnum sourceType;

	/** 原始文件名称 */
	@Schema(description = "原始文件名称")
	private String fileName;

	/** 文件访问地址 */
	@Schema(description = "文件访问地址")
	private String fileUrl;

	/** 文件哈希值 */
	@Schema(description = "文件哈希值")
	private String fileHash;

	/** 文件扩展名 */
	@Schema(description = "文件扩展名")
	private String fileExtension;

	/** 文件内容类型 */
	@Schema(description = "文件内容类型")
	private String contentType;

	/** 文件大小 */
	@Schema(description = "文件大小，单位为字节")
	private Long fileSize;

	/** 文件解析正文 */
	@Schema(description = "文件解析正文")
	private String parsedContent;

	/** 解析正文长度 */
	@Schema(description = "解析正文长度")
	private Integer contentLength;

	/** 创建时间 */
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

}
