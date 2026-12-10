package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 问数数据报告 Mapper。
 */
@Mapper
public interface AiDataReportMapper extends FrameBaseMapper<AiDataReportEntity> {

	/**
	 * 按分享令牌查询已开启分享且未删除的报告（忽略租户行拦截）。
	 * <p>
	 * share_enabled = YesNoEnum.YES，del_flag = CommonConstants.STATUS_NORMAL。
	 * SQL 字面量需与上述常量保持一致。
	 * </p>
	 * @param token 匿名分享令牌
	 * @return 报告实体，不存在时返回 null
	 */
	@InterceptorIgnore(tenantLine = "true")
	@Select("""
			SELECT * FROM ai_data_report
			WHERE share_token = #{token} AND share_enabled = '1' AND del_flag = '0'
			LIMIT 1
			""")
	AiDataReportEntity selectSharedByToken(@Param("token") String token);
}
