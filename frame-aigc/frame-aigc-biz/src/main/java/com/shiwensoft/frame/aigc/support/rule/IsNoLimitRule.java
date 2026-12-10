package com.shiwensoft.frame.aigc.support.rule;

import com.shiwensoft.frame.aigc.dto.ChatMessageContext;
import com.shiwensoft.frame.aigc.support.chatrisk.ChatRiskConfigService;
import com.yomahub.liteflow.core.NodeBooleanComponent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 首先读取租户配置并判断豁免，命中任意一类白名单即跳过全部聊天风控。 */
@Component("isNoLimit")
@RequiredArgsConstructor
public class IsNoLimitRule extends NodeBooleanComponent {

	private final ChatRiskConfigService configService;

	@Override
	public boolean processBoolean() {
		ChatMessageContext context = getContextBean(ChatMessageContext.class);
		var config = configService.current();
		context.setRiskConfig(config);
		return !config.getEnabled() || configService.isWhitelisted(config, context);
	}

}
