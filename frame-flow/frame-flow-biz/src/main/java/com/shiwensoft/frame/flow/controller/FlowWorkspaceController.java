package com.shiwensoft.frame.flow.controller;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.flow.entity.FlowDraft;
import com.shiwensoft.frame.flow.dto.FlowDraftDTO;
import com.shiwensoft.frame.flow.service.IFlowDraftService;
import com.shiwensoft.frame.flow.service.IFlowNoticeService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Objects;

/** 当前登录用户的流程工作区；不接受客户端指定租户或用户身份。 */
@Tag(name = "流程工作区", description = "当前用户草稿，以及本人发起实例的催办")
@RestController
@RequestMapping("/workspace")
@RequiredArgsConstructor
public class FlowWorkspaceController {

	private final IFlowDraftService draftService;

	private final IFlowNoticeService noticeService;

	private long tenant() {
		return Objects.requireNonNull(TenantContextHolder.getTenantId(), "缺少租户");
	}

	private long user() {
		return Objects.requireNonNull(SecurityUtils.getUser(), "请登录").getId();
	}

	/**
	 * 保存个人草稿。
	 * @param draft 草稿内容与版本号，字段约束由注解校验
	 * @return 新版本草稿
	 * @throws org.springframework.web.bind.MethodArgumentNotValidException 草稿类型、标题或流程 ID
	 * 不满足注解约束
	 * @throws IllegalArgumentException 内容超过 1 MB 或不是 JSON 对象
	 * @throws IllegalStateException 草稿不属于当前用户、已删除或版本冲突
	 */
	@Operation(summary = "保存个人草稿")
	@SysLog("保存个人草稿")
	@PostMapping("/drafts")
	public R<FlowDraft> save(@Valid @RequestBody FlowDraftDTO draft) {
		return R.ok(draftService.saveDraft(tenant(), user(), draft));
	}

	/**
	 * 查询个人草稿。
	 * @param page 分页参数 current、size，受全局分页上限约束
	 * @param kind DESIGN 或 APPLICATION
	 * @param flowId 可选的流程 ID，为空时查询全部流程
	 * @return 草稿摘要分页，不含表单载荷
	 */
	@Operation(summary = "分页查询个人草稿")
	@GetMapping("/drafts")
	public R<IPage<FlowDraft>> page(@ParameterObject Page<FlowDraft> page, @RequestParam String kind,
			@RequestParam(required = false) String flowId) {
		return R.ok(draftService.pageDraft(page, tenant(), user(), kind, flowId));
	}

	/**
	 * 读取草稿详情。
	 * @param id 草稿 ID
	 * @return 当前用户草稿
	 * @throws IllegalStateException 草稿不存在或不属于当前用户
	 */
	@Operation(summary = "读取个人草稿")
	@GetMapping("/drafts/{id}")
	public R<FlowDraft> get(@PathVariable String id) {
		return R.ok(draftService.getDraft(tenant(), user(), id));
	}

	/**
	 * 按版本删除草稿。
	 * @param id 草稿 ID
	 * @param revision 草稿版本
	 * @return 是否成功删除；不存在、不属于当前用户或版本冲突时为 false
	 */
	@Operation(summary = "按版本删除个人草稿")
	@SysLog("按版本删除个人草稿")
	@DeleteMapping("/drafts/{id}")
	public R<Boolean> delete(@PathVariable String id, @RequestParam long revision) {
		return R.ok(draftService.removeDraft(tenant(), user(), id, revision));
	}

	/**
	 * 对自己发起的实例催办。
	 * @param id 实例 ID
	 * @return 接收催办任务数
	 * @throws IllegalStateException 非发起人、实例已结束、无可催办任务或十分钟内重复催办
	 */
	@Operation(summary = "催办本人发起的实例")
	@SysLog("催办本人发起的实例")
	@PostMapping("/instances/{id}/urge")
	public R<Integer> urge(@PathVariable String id) {
		return R.ok(noticeService.urge(tenant(), user(), id));
	}

}
