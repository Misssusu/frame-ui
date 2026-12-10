package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiChatRiskConfigEntity;
import org.apache.ibatis.annotations.*;

/** 显式限定租户，更新时比较版本；不依赖调用线程是否跳过租户拦截器。 */
@Mapper
public interface AiChatRiskConfigMapper {

	@Select("SELECT tenant_id, config_json, version FROM ai_chat_risk_config WHERE tenant_id = #{tenantId}")
	AiChatRiskConfigEntity find(@Param("tenantId") Long tenantId);

	@Insert("""
		INSERT INTO ai_chat_risk_config (tenant_id, config_json, version, create_by, create_time, update_by, update_time)
		VALUES (#{tenantId}, #{json}, 1, #{username}, NOW(), #{username}, NOW())
		""")
	int create(@Param("tenantId") Long tenantId, @Param("json") String json, @Param("username") String username);

	@Update("""
		UPDATE ai_chat_risk_config SET config_json = #{json}, version = version + 1,
		update_by = #{username}, update_time = NOW()
		WHERE tenant_id = #{tenantId} AND version = #{version}
		""")
	int update(@Param("tenantId") Long tenantId, @Param("version") int version,
			@Param("json") String json, @Param("username") String username);

}
