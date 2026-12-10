package com.shiwensoft.frame.aigc.support.listener;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayUsageDailyEntity;
import com.shiwensoft.frame.aigc.mapper.AiGatewayUsageDailyMapper;
import com.shiwensoft.frame.aigc.support.event.AiGatewayFactRecorded;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * 从终态调用事实异步形成日用量查询聚合。
 *
 * @author frame
 * @date 2026/08/15
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiGatewayUsageDailyListener {

	private final AiGatewayUsageDailyMapper usageDailyMapper;

	/**
	 * 事务提交后异步累加终态调用到日统计。失败只记日志，不回滚调用事实。
	 * @param fact 已落库的终态调用
	 */
	@Async
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void aggregate(AiGatewayFactRecorded fact) {
		AiGatewayCallEntity call = fact.call();
		try {
			AiGatewayUsageDailyEntity daily = new AiGatewayUsageDailyEntity();
			daily.setId(IdWorker.getId());
			daily.setStatDate(call.getCreateTime().toLocalDate());
			daily.setUsername(call.getUsername());
			daily.setDeptId(call.getDeptId());
			daily.setProviderId(Objects.requireNonNullElse(call.getProviderId(), 0L));
			daily.setModelId(Objects.requireNonNullElse(call.getModelId(), 0L));
			daily.setProviderName(Objects.requireNonNullElse(call.getProviderName(), "unknown"));
			daily.setModelName(Objects.requireNonNullElse(call.getModelName(), "unknown"));
			boolean rejected = Objects.equals(AiGatewayConstants.CALL_STATUS_REJECTED, call.getCallStatus());
			boolean success = Objects.equals(AiGatewayConstants.CALL_STATUS_SUCCESS, call.getCallStatus());
			boolean cancelled = Objects.equals(AiGatewayConstants.CALL_STATUS_CANCELLED, call.getCallStatus());
			daily.setCallCount(1L);
			daily.setSuccessCount(success ? 1L : 0L);
			daily.setRejectCount(rejected ? 1L : 0L);
			daily.setErrorCount(!rejected && !success && !cancelled ? 1L : 0L);
			daily.setCancelCount(cancelled ? 1L : 0L);
			daily.setPromptTokens(value(call.getPromptTokens()));
			daily.setCompletionTokens(value(call.getCompletionTokens()));
			daily.setTotalTokens(value(call.getTotalTokens()));
			daily.setCachedTokens(value(call.getCachedTokens()));
			daily.setReasoningTokens(value(call.getReasoningTokens()));
			daily.setTenantId(call.getTenantId());
			LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
			daily.setCreateTime(now);
			daily.setUpdateTime(now);
			usageDailyMapper.upsertIncrement(daily);
		}
		catch (Exception exception) {
			log.warn("AI 网关日聚合失败 callId={}", call.getId(), exception);
		}
	}

	private long value(Long value) {
		return Objects.requireNonNullElse(value, 0L);
	}

}
