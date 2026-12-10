package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.common.sensitive.annotation.Sensitive;
import com.shiwensoft.frame.common.sensitive.core.SensitiveTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * PigWork 桌面端可安装的 MCP 当前配置。
 *
 * @author frame
 */
@Data
@Builder
@Schema(description = "PigWork 桌面端 MCP 安装内容")
public class AiMcpConfigDesktopVO {

	@Schema(description = "MCP 配置 ID")
	private Long mcpId;

	@Schema(description = "服务器名称")
	private String name;

	@Schema(description = "描述")
	private String description;

	@Schema(description = "类型")
	private String mcpType;

	@Schema(description = "命令")
	private String command;

	@Sensitive(type = SensitiveTypeEnum.QUERY_PARAM)
	@Schema(description = "MCP 服务地址")
	private String sseUrl;

	@Schema(description = "命令参数")
	private String parameters;

	@Schema(description = "需要用户在桌面端填写的环境变量或请求头名称")
	private List<String> environmentVariableNames;

	@Schema(description = "是否启用")
	private String mcpEnabled;

	@Schema(description = "更新时间")
	private LocalDateTime updateTime;

}
