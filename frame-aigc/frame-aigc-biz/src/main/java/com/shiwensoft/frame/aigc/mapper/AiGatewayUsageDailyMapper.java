package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiGatewayUsageDailyEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 网关日用量聚合数据访问接口。
 *
 * @author frame
 * @date 2026/08/15
 */
@Mapper
public interface AiGatewayUsageDailyMapper extends FrameBaseMapper<AiGatewayUsageDailyEntity> {

	/**
	 * 按租户+用户名+日期+厂商+模型累加用量；冲突时把计数与 Token 加到已有行上。
	 * @param entity 本次增量，id 仅在插入时使用
	 * @return 影响行数
	 */
	@Insert("""
			insert into ai_gateway_usage_daily
			(id, stat_date, username, dept_id, provider_id, model_id, provider_name, model_name,
			 call_count, success_count, reject_count, error_count, cancel_count,
			 prompt_tokens, completion_tokens, total_tokens, cached_tokens, reasoning_tokens,
			 tenant_id, create_time, update_time)
			values
			(#{id}, #{statDate}, #{username}, #{deptId}, #{providerId}, #{modelId}, #{providerName}, #{modelName},
			 #{callCount}, #{successCount}, #{rejectCount}, #{errorCount}, #{cancelCount},
			 #{promptTokens}, #{completionTokens}, #{totalTokens}, #{cachedTokens}, #{reasoningTokens},
			 #{tenantId}, #{createTime}, #{updateTime})
			on duplicate key update
			dept_id = values(dept_id),
			provider_name = values(provider_name),
			model_name = values(model_name),
			call_count = call_count + values(call_count),
			success_count = success_count + values(success_count),
			reject_count = reject_count + values(reject_count),
			error_count = error_count + values(error_count),
			cancel_count = cancel_count + values(cancel_count),
			prompt_tokens = prompt_tokens + values(prompt_tokens),
			completion_tokens = completion_tokens + values(completion_tokens),
			total_tokens = total_tokens + values(total_tokens),
			cached_tokens = cached_tokens + values(cached_tokens),
			reasoning_tokens = reasoning_tokens + values(reasoning_tokens),
			update_time = values(update_time)
			""")
	int upsertIncrement(AiGatewayUsageDailyEntity entity);

}
