package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountBatchOpenDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountBatchOpenResult;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountUpdateDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAdjustmentDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayDailyQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayEventQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayQuotaModeDTO;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayEventEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayUsageDailyEntity;

import java.util.List;

/**
 * AI 网关管理与个人查询服务。
 *
 * @author frame
 * @date 2026/08/15
 */
public interface AiGatewayManagementService {

	/**
	 * 查询当前登录用户可见的额度账户。
	 * @return 租户策略（若存在）+ 本人用户账户；未开通时为空列表，不会为 null
	 */
	List<AiGatewayAccountEntity> myAccounts();

	/**
	 * 分页查询当前用户的账本事件。
	 * @param page 分页参数
	 * @param query 过滤条件，用户名会固定为当前用户
	 * @return 事件分页
	 */
	Page<AiGatewayEventEntity> myEvents(Page<AiGatewayEventEntity> page, AiGatewayEventQueryDTO query);

	/**
	 * 分页查询当前用户的日用量。
	 * @param page 分页参数
	 * @param query 过滤条件，日期范围缺省为近 7 天，最长 366 天
	 * @return 日统计分页
	 */
	Page<AiGatewayUsageDailyEntity> myDaily(Page<AiGatewayUsageDailyEntity> page, AiGatewayDailyQueryDTO query);

	/**
	 * 查询当前租户的网关默认策略。
	 * @return 租户策略账户；尚未初始化时为 null
	 */
	AiGatewayAccountEntity tenantPolicy();

	/**
	 * 初始化当前租户的网关默认策略；已存在则直接返回。
	 * @return 租户策略账户
	 */
	AiGatewayAccountEntity initializeTenantPolicy();

	/**
	 * 按数据权限分页查询网关账户。
	 * @param page 分页参数
	 * @param query 账户类型、用户名、状态等过滤
	 * @return 账户分页
	 */
	Page<AiGatewayAccountEntity> accountPage(Page<AiGatewayAccountEntity> page, AiGatewayAccountEntity query);

	/**
	 * 按数据权限分页查询账本事件。
	 * @param page 分页参数
	 * @param query 过滤条件
	 * @return 事件分页
	 */
	Page<AiGatewayEventEntity> eventPage(Page<AiGatewayEventEntity> page, AiGatewayEventQueryDTO query);

	/**
	 * 按数据权限分页查询日统计。
	 * @param page 分页参数
	 * @param query 过滤条件，日期范围缺省为近 7 天，最长 366 天
	 * @return 日统计分页
	 */
	Page<AiGatewayUsageDailyEntity> dailyPage(Page<AiGatewayUsageDailyEntity> page, AiGatewayDailyQueryDTO query);

	/**
	 * 批量为当前租户用户开通网关账户。
	 * @param dto 用户ID列表，单次最多 200 个
	 * @return 新开通账户与跳过的用户ID
	 */
	AiGatewayAccountBatchOpenResult openUserAccounts(AiGatewayAccountBatchOpenDTO dto);

	/**
	 * 为单个用户开通网关账户；已存在则返回原账户。
	 * @param userId 用户ID
	 * @return 用户网关账户
	 */
	AiGatewayAccountEntity createUserAccount(Long userId);

	/**
	 * 关闭用户网关账户与额度配置，保留历史账目；存在预占额度时拒绝关闭。
	 * @param id 当前租户的用户账户ID
	 */
	void closeUserAccount(Long id);

	/**
	 * 修改账户启用状态与限流值。限流字段传 null 表示不限或继承租户。
	 * @param id 账户ID
	 * @param dto 更新内容
	 * @return 更新后的账户
	 */
	AiGatewayAccountEntity updateAccount(Long id, AiGatewayAccountUpdateDTO dto);

	/**
	 * 对已有有限额度做增量调整。
	 * @param id 账户ID
	 * @param dto 周期、调整量与原因
	 * @return 更新后的账户
	 */
	AiGatewayAccountEntity adjust(Long id, AiGatewayAdjustmentDTO dto);

	/**
	 * 在「不限/继承」与「有限」之间切换额度模式。
	 * @param id 账户ID
	 * @param dto 周期、模式与原因
	 * @return 更新后的账户
	 */
	AiGatewayAccountEntity changeQuotaMode(Long id, AiGatewayQuotaModeDTO dto);

}
