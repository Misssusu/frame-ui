package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 网关物理调用数据访问接口。
 *
 * @author frame
 * @date 2026/08/16
 */
@Mapper
public interface AiGatewayCallMapper extends FrameBaseMapper<AiGatewayCallEntity> {

	@Select("select * from ai_gateway_call where tenant_id = #{tenantId} and id = #{id} for update")
	AiGatewayCallEntity selectByIdForUpdate(@Param("tenantId") Long tenantId, @Param("id") Long id);

}
