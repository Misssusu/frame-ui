package com.shiwensoft.frame.aigc.service.impl;

import java.time.Instant;
import java.util.*;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.common.job.model.JobView;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiAutomationForm;
import com.shiwensoft.frame.aigc.entity.AiAutomationRunEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.mapper.AiAutomationRunMapper;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.service.AutomationService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.job.annotation.FrameJobHandler;
import com.shiwensoft.frame.common.job.handler.JobContext;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.service.JobService;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.common.security.component.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AutomationServiceImpl implements AutomationService {

	static final String HANDLER = "aigc.automation";
	static final String ZONE = "Asia/Shanghai";

	private final AiAutomationRunMapper runs;

	private final AutomationArtifacts artifacts;

	private final JobService jobs;

	private final AutomationQueue queue;

	private final AiSkillsService skills;

	private final PermissionService permissions;

	private final Instant startup = Instant.now();

	private void requireRunPermission() {
		if (!permissions.hasPermission("knowledge_automation_run"))
			throw new AccessDeniedException("需要自动化任务执行权限");
	}

	private static long tenant() {
		var user = SecurityUtils.getUser();
		if (user == null || user.getTenantId() == null
				|| !user.getTenantId().equals(TenantContextHolder.getTenantId())) {
			throw new AccessDeniedException("需要已登录的本租户用户");
		}
		return user.getTenantId();
	}

	@Override
	public List<Map<String, String>> skills() {
		tenant();
		return skills
			.list(Wrappers.<AiSkillsEntity>lambdaQuery()
				.select(AiSkillsEntity::getSkillId, AiSkillsEntity::getName)
				.eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode()))
			.stream()
			.map(s -> Map.of("id", s.getSkillId().toString(), "name", s.getName()))
			.toList();
	}

	@Override
	@Transactional
	public void save(AiAutomationForm form, boolean create) {
		var user = Objects.requireNonNull(SecurityUtils.getUser());
		long tenant = tenant();
		long executorId = user.getId();
		String executor = user.getUsername();
		if (!create) {
			var job = task(tenant, form.id());
			var original = JSONUtil.parseObj(job.parameters());
			boolean contentChanged = !form.prompt().equals(original.getStr("prompt")) || !form.skills().equals(original.getStr("skills"));
			if (job.enabled() && (contentChanged || !form.cron().equals(job.cron())))
				requireRunPermission();
			flushDue(job, tenant);
			if (!contentChanged) {
				executorId = original.getLong("executorId");
				executor = original.getStr("executor");
			}
		}
		String parameters = JSONUtil.createObj().set("prompt", form.prompt()).set("skills", form.skills())
			.set("executorId", executorId).set("executor", executor).toString();
		var request = new JobRequest(form.name(), HANDLER, parameters, form.cron(), ZONE);
		if (create) {
			if (form.enable())
				requireRunPermission();
			var job = jobs.create(tenant, request);
			if (form.enable())
				jobs.enable(tenant, job.id());
		}
		else {
			jobs.update(tenant, form.id(), request);
		}
	}

	private static <T> T required(T value) {
		if (value == null)
			throw new EmptyResultDataAccessException(1);
		return value;
	}

	/** 锁住调度行后读取，保证随后的启停状态与权限判断和本事务内的任务修改基于同一份数据。 */
	private JobView task(long tenant, String id) {
		JobView job;
		try {
			job = jobs.lockView(tenant, id);
		}
		catch (IllegalArgumentException missing) {
			throw new EmptyResultDataAccessException("任务不可用", 1, missing);
		}
		if (!HANDLER.equals(job.handler()))
			throw new EmptyResultDataAccessException(1);
		return job;
	}

	@Override
	@Transactional
	public void delete(String id) {
		long tenant = tenant();
		task(tenant, id);
		jobs.delete(tenant, id);
	}

	@Override
	@Transactional
	public long toggle(String id, boolean enable) {
		var job = task(tenant(), id);
		if (enable)
			requireRunPermission();
		flushDue(job, tenant());
		if (enable)
			jobs.enable(tenant(), id);
		else
			jobs.pause(tenant(), id);
		return runs.selectCount(Wrappers.<AiAutomationRunEntity>lambdaQuery()
			.eq(AiAutomationRunEntity::getTenantId, tenant()).eq(AiAutomationRunEntity::getTaskId, id)
			.in(AiAutomationRunEntity::getStatus, "WAITING", "RUNNING"));
	}

	@Override
	@Transactional
	public void manual(String id) {
		queue.enqueue(task(tenant(), id), tenant(), "MANUAL", Instant.now());
	}

	/**
	 * 按已结束记录（含已取消）的提示词和技能快照重新入队一次。
	 * @param id 已结束的执行记录 ID
	 * @throws EmptyResultDataAccessException 记录不存在、属于其他租户或尚未结束
	 * @throws AccessDeniedException 调用者不是已登录的本租户用户
	 */
	@Override
	@Transactional
	public void rerun(String id) {
		var original = required(runs.selectOne(Wrappers.<AiAutomationRunEntity>lambdaQuery()
			.eq(AiAutomationRunEntity::getTenantId, tenant()).eq(AiAutomationRunEntity::getId, id)
			.in(AiAutomationRunEntity::getStatus, "SUCCESS", "FAILED", "UNKNOWN", AiAutomationRunMapper.CANCELLED)));
		var run = new AiAutomationRunEntity();
		run.setTenantId(original.getTenantId());
		run.setTaskId(original.getTaskId());
		run.setName(original.getName());
		run.setExecutorId(original.getExecutorId());
		run.setExecutor(original.getExecutor());
		run.setPrompt(original.getPrompt());
		run.setSkills(original.getSkills());
		queue.enqueue(run, "RERUN", Instant.now());
	}

	/**
	 * 取消本租户等待中或执行中的记录；执行节点最迟一个轮询周期后发现令牌失效并停止。
	 * @param id 执行记录 ID
	 * @throws AccessDeniedException 调用者不是已登录的本租户用户
	 * @throws IllegalStateException 记录不存在、属于其他租户或已结束
	 */
	@Override
	public void cancel(String id) {
		String username = Objects.requireNonNull(SecurityUtils.getUser()).getUsername();
		if (runs.cancel(tenant(), id, System.currentTimeMillis(), "已由 " + username + " 取消") == 0)
			throw new IllegalStateException("执行记录已结束或不存在");
	}

	@FrameJobHandler(value = HANDLER, applicationManaged = true, description = "AI 自动化任务入队")
	@Override
	@Transactional
	public R<?> trigger(JobContext context) {
		var job = task(context.tenantId(), context.jobId());
		if (job.enabled()) {
			context.setNextExecution(queue.enqueueDue(job, context.tenantId(), context.scheduledAt(), startup));
		}
		return R.ok();
	}

	private void flushDue(JobView job, long tenant) {
		if (job.enabled() && job.nextExecution() != null)
			queue.enqueueDue(job, tenant, Instant.ofEpochMilli(job.nextExecution()), startup);
	}

	@Override
	public Map<String, Object> page(boolean history, String name, String taskId, String status, int current, int size) {
		if (current < 1 || size < 1 || size > 100)
			throw new IllegalArgumentException("分页参数无效");
		boolean named = name != null && !name.isBlank();
		if (history) {
			var query = Wrappers.<AiAutomationRunEntity>query()
				.select("id", "name", "executor", "trigger_type", "planned", "started", "finished", "status", "model", "task_id")
				.eq("tenant_id", tenant()).like(named, "name", name)
				.eq(taskId != null && !taskId.isBlank(), "task_id", taskId)
				.eq(status != null && !status.isBlank(), "status", status).orderByDesc("planned", "seq");
			var page = runs.selectMapsPage(new Page<>(current, size), query);
			return Map.of("records", page.getRecords(), "total", page.getTotal());
		}
		var tasks = jobs.page(tenant(), name, null, current, size, HANDLER);
		var records = tasks.records().stream().map(job -> {
			var parameters = JSONUtil.parseObj(job.parameters());
			String selected = parameters.getStr("skills");
			var row = new LinkedHashMap<String, Object>();
			row.put("id", job.id());
			row.put("name", job.name());
			row.put("cron", job.cron());
			row.put("enabled", job.enabled());
			row.put("nextExecution", job.nextExecution());
			row.put("executor", parameters.getStr("executor"));
			row.put("prompt", parameters.getStr("prompt"));
			row.put("skillIds", selected.isEmpty() ? List.of() : List.of(selected.split(",")));
			return row;
		}).toList();
		return Map.of("records", records, "total", tasks.total());
	}

	@Override
	public Map<String, Object> detail(String id) {
		var run = required(runs.selectMaps(Wrappers.<AiAutomationRunEntity>query()
			.select("id", "name", "executor", "trigger_type", "planned", "started", "finished", "status", "model", "prompt", "skills", "result", "files")
			.eq("tenant_id", tenant()).eq("id", id)).stream().findFirst().orElse(null));
		run.put("files", AutomationArtifacts.list((String) run.get("files")));
		return run;
	}

	@Override
	public Download download(String run, String file) {
		long tenant = tenant();
		var history = required(runs.selectOne(Wrappers.<AiAutomationRunEntity>lambdaQuery()
			.select(AiAutomationRunEntity::getFiles).eq(AiAutomationRunEntity::getTenantId, tenant)
			.eq(AiAutomationRunEntity::getId, run)));
		var entry = AutomationArtifacts.list(history.getFiles()).stream().filter(ref -> file.equals(ref.get("id")))
			.findFirst().orElseThrow(() -> new EmptyResultDataAccessException(1));
		return new Download(entry.get("name"), artifacts.read(tenant, run, file));
	}

}
