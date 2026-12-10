package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.dto.AiWorkBrandConfigDTO;
import com.shiwensoft.frame.aigc.mapper.AiWorkBrandConfigMapper;
import com.shiwensoft.frame.aigc.service.AiWorkBrandConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 固定全局记录的读写入口，租户共享语义由 Mapper 保持。 */
@Service
@RequiredArgsConstructor
public class AiWorkBrandConfigServiceImpl implements AiWorkBrandConfigService {

	private final AiWorkBrandConfigMapper mapper;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public AiWorkBrandConfigDTO getConfig() {
		return mapper.getConfig();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void saveConfig(AiWorkBrandConfigDTO config) {
		mapper.saveConfig(config);
	}

}
