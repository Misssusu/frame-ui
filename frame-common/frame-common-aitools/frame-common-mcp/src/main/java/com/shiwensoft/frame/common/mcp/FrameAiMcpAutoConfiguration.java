package com.shiwensoft.frame.common.mcp;

import com.shiwensoft.frame.common.core.factory.YamlPropertySourceFactory;
import com.shiwensoft.frame.common.mcp.config.FrameSecurityToolAspect;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

/**
 * Frame AI MCP 自动配置类
 *
 * @author frame
 * @date 2025/07/22
 */
@PropertySource(value = "classpath:mcp-config.yaml", factory = YamlPropertySourceFactory.class)
@Configuration(proxyBeanMethods = false)
public class FrameAiMcpAutoConfiguration {

	@Bean
	public FrameSecurityToolAspect toolAspect() {
		return new FrameSecurityToolAspect();
	}

}
