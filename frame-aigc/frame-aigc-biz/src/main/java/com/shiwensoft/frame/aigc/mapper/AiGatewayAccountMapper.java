package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 网关账户数据访问接口。
 *
 * @author frame
 * @date 2026/08/15
 */
@Mapper
public interface AiGatewayAccountMapper extends FrameBaseMapper<AiGatewayAccountEntity> {

	/**
	 * 按租户与主键锁定账户行，供额度调整与预占使用。
	 * @param tenantId 租户ID
	 * @param id 账户ID
	 * @return 账户，不存在或不属于该租户时为 null
	 */
	AiGatewayAccountEntity selectByIdForUpdate(@Param("tenantId") Long tenantId, @Param("id") Long id);

}
