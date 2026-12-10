package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 标书引用资料。
 */
@Data
@Schema(description = "AI 标书引用资料")
public class AiTenderReferenceVO {

	@Schema(description = "引用资料 ID")
	private Long id;

	@Schema(description = "项目 ID")
	private Long projectId;

	@Schema(description = "引用资料类型")
	private AiTenderReferenceTypeEnum referenceType;

	@Schema(description = "知识库 ID")
	private Long datasetId;

	@Schema(description = "知识库名称")
	private String datasetName;

	@Schema(description = "引用文件名称")
	private String fileName;

	@Schema(description = "引用文件访问地址")
	private String fileUrl;

	@Schema(description = "引用文件扩展名")
	private String fileExtension;

	@Schema(description = "引用文件大小，单位字节")
	private Long fileSize;

	@Schema(description = "引用资料处理状态")
	private AiTenderReferenceStatusEnum status;

	@Schema(description = "创建时间")
	private LocalDateTime createTime;

}
