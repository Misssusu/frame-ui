package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * AI 网关日统计查询参数。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关日统计查询参数")
public class AiGatewayDailyQueryDTO {

	@Schema(description = "用户名，前缀匹配")
	private String username;

	@Schema(description = "模型名称")
	private String modelName;

	@Schema(description = "统计起始日期，含；缺省为结束日前 6 天")
	private LocalDate startDate;

	@Schema(description = "统计结束日期，含；缺省为当天")
	private LocalDate endDate;

}
