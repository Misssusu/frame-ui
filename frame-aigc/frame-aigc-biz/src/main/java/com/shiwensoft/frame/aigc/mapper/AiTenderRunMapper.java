package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderRunEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 投标运行记录 Mapper。
 * <p>
 * XML 中的 {@code del_flag = '0'} 与 {@code CommonConstants.STATUS_NORMAL} 保持一致。
 */
@Mapper
public interface AiTenderRunMapper extends FrameBaseMapper<AiTenderRunEntity> {

	/**
	 * 查询项目最新运行记录。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 最新运行记录
	 */
	AiTenderRunEntity selectLatest(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	/**
	 * 按租户查询运行记录。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 * @return 运行记录
	 */
	AiTenderRunEntity selectInTenant(@Param("runId") Long runId, @Param("tenantId") Long tenantId);

	/**
	 * 锁定运行记录。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 * @return 运行记录
	 */
	AiTenderRunEntity selectCurrentInTenantForUpdate(@Param("runId") Long runId,
			@Param("tenantId") Long tenantId);

	/**
	 * 锁定项目的运行记录范围，串行化启动与删除操作。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 已锁定的运行 ID
	 */
	List<Long> lockByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	/**
	 * 统计项目的活动任务。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 活动任务数量
	 */
	long countActive(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	/**
	 * 锁定项目的活动任务。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 活动任务
	 */
	List<AiTenderRunEntity> selectActiveByProjectForUpdate(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	/**
	 * 将待执行任务原子更新为执行中。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 * @param startTime 开始时间
	 * @return 影响行数
	 */
	int markRunning(@Param("runId") Long runId, @Param("tenantId") Long tenantId,
			@Param("startTime") LocalDateTime startTime);

	/**
	 * 逻辑删除项目的运行记录。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

}
