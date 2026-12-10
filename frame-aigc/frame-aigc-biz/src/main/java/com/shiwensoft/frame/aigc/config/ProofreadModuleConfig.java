package com.shiwensoft.frame.aigc.config;

import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 审校模块内部能力配置。
 */
@Configuration
public class ProofreadModuleConfig {

	@Bean
	public ProofreadAnchorService proofreadAnchorService() {
		return new ProofreadAnchorService();
	}
}
