package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiGatewayQuotaCounterEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 网关额度计数数据访问接口。
 *
 * @author frame
 * @date 2026/08/16
 */
@Mapper
public interface AiGatewayQuotaCounterMapper extends FrameBaseMapper<AiGatewayQuotaCounterEntity> {

	@Select("select * from ai_gateway_quota_counter where tenant_id = #{tenantId} and account_id = #{accountId} for update")
	AiGatewayQuotaCounterEntity selectByAccountIdForUpdate(@Param("tenantId") Long tenantId,
			@Param("accountId") Long accountId);

}
