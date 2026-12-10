package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** OpenCode 执行配置。按 username 复用 沙箱和工作区。 */
@Data
@ConfigurationProperties("pig.ai.agent")
public class A2aAgentProperties {

	private int maxUsers = 4;

	/** 同一 Docker 上不同部署使用不同标识；重启时保持不变以复用用户数据卷。 */
	private String runtimeId = "frame";

	private Duration idleTimeout = Duration.ofMinutes(30);

	private Duration startTimeout = Duration.ofSeconds(90);

	private Duration cancelGracePeriod = Duration.ofSeconds(5);

	private Aio aio = new Aio();

	private Map<String, ScenarioDefinition> scenarios = defaultScenarios();

	private static Map<String, ScenarioDefinition> defaultScenarios() {
		Map<String, ScenarioDefinition> result = new LinkedHashMap<>();
		result.put("super-agent", new ScenarioDefinition(Duration.ofMinutes(10)));
		return result;
	}

	/** AIO 镜像、Docker Engine 连接和用户沙箱资源。 */
	@Data
	public static class Aio {

		private String dockerEndpoint = "http://127.0.0.1:2375";

		/** 后端可达的 Docker 主机地址；为空时使用 dockerEndpoint 的主机。 */
		private String host = "";

		/** Docker 主机发布端口绑定地址。远端部署需改为内网地址。 */
		private String publishHost = "127.0.0.1";

		private Duration requestTimeout = Duration.ofSeconds(90);

		/** 本机缺少 image 时自动拉取的最长等待时间。 */
		private Duration pullTimeout = Duration.ofMinutes(10);

		private String image = "registry.cn-hangzhou.aliyuncs.com/vipmaxpro/sandbox:1.11.0-opencode-fast.9";

		/** 默认镜像仅提供 amd64；ARM Docker 主机需启用 amd64 仿真。 */
		private String platform = "linux/amd64";

		private DataSize memory = DataSize.ofGigabytes(4);

		private double cpus = 2;

	}

	/** 单个业务场景的回合超时配置。 */
	@Data
	public static class ScenarioDefinition {

		private Duration promptTimeout = Duration.ofMinutes(10);

		/** 创建使用默认十分钟回合超时的配置，供 Spring 配置绑定。 */
		public ScenarioDefinition() {
		}

		private ScenarioDefinition(Duration timeout) {
			this.promptTimeout = timeout;
		}

	}

}
