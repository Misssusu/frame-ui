package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.shiwensoft.frame.aigc.dto.AiWorkBrandConfigDTO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 单行全局配置；固定主键，不能按请求租户改变作用域。 */
@Mapper
public interface AiWorkBrandConfigMapper {

	/**
	 * 读取固定主键 1 的全局配置，不按租户过滤。
	 * @return 配置记录；未保存时为 null
	 */
	@InterceptorIgnore(tenantLine = "true")
	@Select("SELECT app_name, logo_light, logo_dark, login_description, copyright, terms_url, privacy_url FROM ai_work_brand_config WHERE id = 1")
	AiWorkBrandConfigDTO getConfig();

	/**
	 * 写入固定主键 1 的全局配置，不改变其租户共享范围。
	 * @param config 已校验的品牌配置，空字段按原值保存
	 */
	@InterceptorIgnore(tenantLine = "true")
	@Insert("""
			INSERT INTO ai_work_brand_config
			(id, app_name, logo_light, logo_dark, login_description, copyright, terms_url, privacy_url)
			VALUES (1, #{appName}, #{logoLight}, #{logoDark}, #{loginDescription}, #{copyright}, #{termsUrl}, #{privacyUrl})
			ON DUPLICATE KEY UPDATE app_name = VALUES(app_name), logo_light = VALUES(logo_light),
			logo_dark = VALUES(logo_dark), login_description = VALUES(login_description),
			copyright = VALUES(copyright), terms_url = VALUES(terms_url), privacy_url = VALUES(privacy_url)
			""")
	void saveConfig(AiWorkBrandConfigDTO config);

}
