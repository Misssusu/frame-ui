package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.entity.AiAutomationRunEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AiAutomationRunMapper extends FrameBaseMapper<AiAutomationRunEntity> {

	/** 执行记录被用户取消后的终态。 */
	String CANCELLED = "CANCELLED";

	String firstPending(@Param("executor") String executor);

	private LambdaUpdateWrapper<AiAutomationRunEntity> run(String id) {
		return Wrappers.lambdaUpdate(AiAutomationRunEntity.class).eq(AiAutomationRunEntity::getId, id);
	}

	private LambdaUpdateWrapper<AiAutomationRunEntity> claimed(String id, String claim) {
		return run(id).eq(AiAutomationRunEntity::getClaimToken, claim);
	}

	default int interruptRunning(String id, long finished, String result) {
		return update(run(id)
			.eq(AiAutomationRunEntity::getStatus, "RUNNING")
			.set(AiAutomationRunEntity::getStatus, "UNKNOWN")
			.set(AiAutomationRunEntity::getResult, result)
			.set(AiAutomationRunEntity::getFinished, finished)
			.set(AiAutomationRunEntity::getClaimToken, null));
	}

	default int recoverWaiting(String id) {
		return update(run(id)
			.eq(AiAutomationRunEntity::getStatus, "WAITING")
			.set(AiAutomationRunEntity::getClaimToken, null));
	}

	default int claim(String id, String claim) {
		return update(run(id)
			.eq(AiAutomationRunEntity::getStatus, "WAITING")
			.isNull(AiAutomationRunEntity::getClaimToken)
			.set(AiAutomationRunEntity::getClaimToken, claim));
	}

	default int releaseWaiting(String id, String claim) {
		return update(claimed(id, claim)
			.eq(AiAutomationRunEntity::getStatus, "WAITING")
			.set(AiAutomationRunEntity::getClaimToken, null));
	}

	default int recordModel(String id, String claim, String model) {
		return update(claimed(id, claim)
			.set(AiAutomationRunEntity::getModel, model));
	}

	default int startRun(String id, String claim, long started) {
		return update(claimed(id, claim)
			.eq(AiAutomationRunEntity::getStatus, "WAITING")
			.set(AiAutomationRunEntity::getStatus, "RUNNING")
			.set(AiAutomationRunEntity::getStarted, started));
	}

	default int finish(String id, String claim, String status, String result, long finished) {
		return update(claimed(id, claim)
			.set(AiAutomationRunEntity::getStatus, status)
			.set(AiAutomationRunEntity::getResult, result)
			.set(AiAutomationRunEntity::getFinished, finished)
			.set(AiAutomationRunEntity::getClaimToken, null));
	}

	/**
	 * 将本租户等待中或执行中的记录改为已取消并清除认领令牌；执行节点轮询发现令牌失效即中止，迟到的终态也无法覆盖取消结果。
	 * @param tenant 记录所属租户
	 * @param id 执行记录 ID
	 * @param finished 取消时间，毫秒时间戳
	 * @param result 写入结果字段的取消说明
	 * @return 更新行数；记录不存在、属于其他租户或已结束时为 0
	 */
	default int cancel(long tenant, String id, long finished, String result) {
		return update(run(id)
			.eq(AiAutomationRunEntity::getTenantId, tenant)
			.in(AiAutomationRunEntity::getStatus, "WAITING", "RUNNING")
			.set(AiAutomationRunEntity::getStatus, CANCELLED)
			.set(AiAutomationRunEntity::getResult, result)
			.set(AiAutomationRunEntity::getFinished, finished)
			.set(AiAutomationRunEntity::getClaimToken, null));
	}

	/**
	 * 判断执行节点是否仍持有记录的认领令牌。
	 * @param id 执行记录 ID
	 * @param claim 执行节点领取时写入的令牌
	 * @return 令牌仍有效时为 true；记录已取消、结束或被他人认领时为 false
	 */
	default boolean holdsClaim(String id, String claim) {
		return exists(Wrappers.lambdaQuery(AiAutomationRunEntity.class)
			.eq(AiAutomationRunEntity::getId, id)
			.eq(AiAutomationRunEntity::getClaimToken, claim));
	}

	AiAutomationRunEntity lockFiles(@Param("id") String id, @Param("claim") String claim);

	default int updateFiles(String id, String claim, String files) {
		return update(claimed(id, claim)
			.set(AiAutomationRunEntity::getFiles, files));
	}

}
