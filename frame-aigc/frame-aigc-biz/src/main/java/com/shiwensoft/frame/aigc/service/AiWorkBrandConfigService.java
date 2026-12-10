package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiWorkBrandConfigDTO;

/** 全租户共享的桌面品牌配置服务。 */
public interface AiWorkBrandConfigService {

	/**
	 * 读取固定主键的全局品牌配置，所有租户共享，不按当前租户过滤。
	 * @return 已保存的配置；尚未保存时返回 null
	 */
	AiWorkBrandConfigDTO getConfig();

	/**
	 * 新建或覆盖固定主键的全局品牌配置，更新结果对所有租户生效。
	 * 调用方负责权限和字段校验；空字符串按原值保存，不表示忽略更新。
	 * @param config 非 null 且已通过校验的完整品牌配置
	 */
	void saveConfig(AiWorkBrandConfigDTO config);

}
