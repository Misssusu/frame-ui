package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountBatchOpenDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountUpdateDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAdjustmentDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayDailyQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayEventQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayQuotaModeDTO;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayEventEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayUsageDailyEntity;
import com.shiwensoft.frame.aigc.service.AiGatewayManagementService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;


/**
 * AI 网关账户、额度与用量管理。
 *
 * @author frame
 * @date 2026/08/15
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiGateway")
@Tag(description = "aiGateway", name = "AI 网关治理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiGatewayController {

	private final AiGatewayManagementService managementService;

	/**
	 * 返回业务拒绝状态，不把账户权限或配置错误转换为服务器异常。
	 * @param exception 当前控制器的业务状态异常
	 * @return 原状态码与业务提示
	 */
	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<R<Void>> handleStatus(ResponseStatusException exception) {
		return ResponseEntity.status(exception.getStatusCode()).body(R.failed(exception.getReason()));
	}

	/**
	 * 请求 JSON 解析失败时不记录可能包含脱敏词的解析片段；返回与全局处理一致的固定提示。
	 * @param exception 请求 JSON 解析异常
	 * @return 固定 HTTP 400 响应，不包含请求内容
	 */
	@ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
	public ResponseEntity<R<Void>> handleUnreadable(Exception exception) {
		return ResponseEntity.badRequest().body(R.failed("请求体格式错误，无法解析"));
	}

	/**
	 * 查询当前登录用户的租户策略与本人账户。
	 * @return 账户列表，未开通时为空列表
	 */
	@GetMapping("/me/accounts")
	@Operation(summary = "查询我的额度账户")
	public R myAccounts() {
		return R.ok(managementService.myAccounts());
	}

	/**
	 * 分页查询当前用户的模型用量与额度流水。
	 * @param page 分页参数
	 * @param query 过滤条件
	 * @return 事件分页
	 */
	@GetMapping("/me/events")
	@Operation(summary = "查询我的模型用量账目")
	public R myEvents(@ParameterObject Page<AiGatewayEventEntity> page,
			@ParameterObject AiGatewayEventQueryDTO query) {
		return R.ok(managementService.myEvents(page, query));
	}

	/**
	 * 分页查询当前用户的日用量。
	 * @param page 分页参数
	 * @param query 日期与模型过滤，范围最长 366 天
	 * @return 日统计分页
	 */
	@GetMapping("/me/daily")
	@Operation(summary = "查询我的日用量")
	public R myDaily(@ParameterObject Page<AiGatewayUsageDailyEntity> page,
			@ParameterObject AiGatewayDailyQueryDTO query) {
		return R.ok(managementService.myDaily(page, query));
	}

	/**
	 * 按数据权限分页查询网关账户。
	 * @param page 分页参数
	 * @param query 账户类型、用户名、状态
	 * @return 账户分页
	 */
	@GetMapping("/accounts")
	@HasPermission("aigc_gateway_view")
	@Operation(summary = "分页查询网关账户")
	public R accounts(@ParameterObject Page<AiGatewayAccountEntity> page,
			@ParameterObject AiGatewayAccountEntity query) {
		return R.ok(managementService.accountPage(page, query));
	}

	/**
	 * 查询当前租户网关默认策略。
	 * @return 租户策略，未初始化时 data 为 null
	 */
	@GetMapping("/accounts/tenant")
	@HasPermission("aigc_gateway_view")
	@Operation(summary = "查询租户网关默认策略")
	public R tenantPolicy() {
		return R.ok(managementService.tenantPolicy());
	}

	/**
	 * 初始化当前租户网关默认策略。需要 {@code aigc_gateway_edit}。
	 * @return 租户策略账户
	 */
	@PostMapping("/accounts/tenant")
	@HasPermission("aigc_gateway_edit")
	@SysLog("初始化 AI 网关租户策略")
	@Operation(summary = "初始化租户网关默认策略")
	public R initializeTenantPolicy() {
		return R.ok(managementService.initializeTenantPolicy());
	}

	/**
	 * 批量开通用户网关账户。需要 {@code aigc_gateway_edit}。
	 * @param dto 用户ID列表
	 * @return 新开通账户与跳过的用户ID
	 */
	@PostMapping("/accounts/users")
	@HasPermission("aigc_gateway_edit")
	@SysLog("批量开通 AI 网关用户账户")
	@Operation(summary = "批量开通用户网关账户")
	public R openUserAccounts(@Valid @RequestBody AiGatewayAccountBatchOpenDTO dto) {
		return R.ok(managementService.openUserAccounts(dto));
	}

	/**
	 * 为单个用户开通网关账户。需要 {@code aigc_gateway_edit}。
	 * @param userId 用户ID
	 * @return 用户账户
	 */
	@PostMapping("/accounts/user/{userId}")
	@HasPermission("aigc_gateway_edit")
	@SysLog("创建 AI 网关用户账户")
	@Operation(summary = "为用户创建网关账户")
	public R createUserAccount(@PathVariable Long userId) {
		return R.ok(managementService.createUserAccount(userId));
	}

	/**
	 * 关闭用户网关账户，保留历史账目。需要 {@code aigc_gateway_edit}。
	 * @param id 账户ID
	 * @return 操作结果
	 */
	@DeleteMapping("/accounts/{id}")
	@HasPermission("aigc_gateway_edit")
	@SysLog("关闭 AI 网关用户账户")
	@Operation(summary = "关闭用户网关账户")
	public R closeUserAccount(@PathVariable Long id) {
		managementService.closeUserAccount(id);
		return R.ok();
	}

	/**
	 * 修改账户状态、限流及租户脱敏策略。需要 {@code aigc_gateway_edit}。
	 * @param id 账户ID
	 * @param dto 状态与 RPM/TPM/并发；仅租户账户可携带脱敏字段
	 * @return 更新后的账户
	 * @throws ResponseStatusException 账户不可访问或配置不合法
	 */
	@PutMapping("/accounts/{id}")
	@HasPermission("aigc_gateway_edit")
	@SysLog("修改 AI 网关账户")
	@Operation(summary = "修改网关账户配置")
	public R updateAccount(@PathVariable Long id, @Valid @RequestBody AiGatewayAccountUpdateDTO dto) {
		return R.ok(managementService.updateAccount(id, dto));
	}

	/**
	 * 增量调整有限额度。需要 {@code aigc_gateway_adjust}。
	 * @param id 账户ID
	 * @param dto 周期、调整量与原因
	 * @return 更新后的账户
	 */
	@PostMapping("/accounts/{id}/adjust")
	@HasPermission("aigc_gateway_adjust")
	@SysLog("调整 AI 网关额度")
	@Operation(summary = "增量调整网关额度")
	public R adjust(@PathVariable Long id, @Valid @RequestBody AiGatewayAdjustmentDTO dto) {
		return R.ok(managementService.adjust(id, dto));
	}

	/**
	 * 切换不限/有限额度模式。需要 {@code aigc_gateway_adjust}。
	 * @param id 账户ID
	 * @param dto 周期、模式与原因
	 * @return 更新后的账户
	 */
	@PostMapping("/accounts/{id}/quota-mode")
	@HasPermission("aigc_gateway_adjust")
	@SysLog("变更 AI 网关额度模式")
	@Operation(summary = "变更不限或有限额度模式")
	public R changeQuotaMode(@PathVariable Long id, @Valid @RequestBody AiGatewayQuotaModeDTO dto) {
		return R.ok(managementService.changeQuotaMode(id, dto));
	}

	/**
	 * 按数据权限分页查询账本事件。
	 * @param page 分页参数
	 * @param query 过滤条件
	 * @return 事件分页
	 */
	@GetMapping("/events")
	@HasPermission("aigc_gateway_view")
	@Operation(summary = "分页查询网关账目")
	public R events(@ParameterObject Page<AiGatewayEventEntity> page,
			@ParameterObject AiGatewayEventQueryDTO query) {
		return R.ok(managementService.eventPage(page, query));
	}

	/**
	 * 按数据权限分页查询日统计。
	 * @param page 分页参数
	 * @param query 日期与模型过滤
	 * @return 日统计分页
	 */
	@GetMapping("/daily")
	@HasPermission("aigc_gateway_view")
	@Operation(summary = "分页查询网关日统计")
	public R daily(@ParameterObject Page<AiGatewayUsageDailyEntity> page,
			@ParameterObject AiGatewayDailyQueryDTO query) {
		return R.ok(managementService.dailyPage(page, query));
	}

}
