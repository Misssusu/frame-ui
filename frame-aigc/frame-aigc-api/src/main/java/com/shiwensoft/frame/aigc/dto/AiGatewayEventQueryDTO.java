package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 网关事件查询参数。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关事件查询参数")
public class AiGatewayEventQueryDTO {

	@Schema(description = "用户名，前缀匹配")
	private String username;

	@Schema(description = "网关调用ID，精确匹配")
	private String requestId;

	@Schema(description = "事件类型")
	private String eventType;

	@Schema(description = "账本类型：QUOTA/CALL")
	private String ledgerType;

	@Schema(description = "模型名称")
	private String modelName;

	@Schema(description = "调用状态")
	private String callStatus;

	@Schema(description = "错误码")
	private String errorCode;

	@Schema(description = "PigWork 一次用户操作ID")
	private String rootRunId;

	@Schema(description = "PigWork/OpenCode 会话ID")
	private String sessionId;

	@Schema(description = "起始时间，含")
	private LocalDateTime startTime;

	@Schema(description = "结束时间，含")
	private LocalDateTime endTime;

}
