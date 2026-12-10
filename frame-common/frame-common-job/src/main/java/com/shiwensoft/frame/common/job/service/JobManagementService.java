package com.shiwensoft.frame.common.job.service;

import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.job.handler.JobHandlerRegistry;
import com.shiwensoft.frame.common.job.model.JobExecutionLog;
import com.shiwensoft.frame.common.job.model.JobPage;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.model.JobView;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Objects;

/** 供 UPMS 和执行器管理接口共同使用的本地操作：取登录租户、校验标识、拒绝业务托管处理器。 */
@RequiredArgsConstructor
public class JobManagementService {

	private final JobService jobs;

	/**
	 * 查询可用于普通任务的处理器。
	 * @return 处理器列表
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 */
	public List<JobHandlerRegistry.Descriptor> handlers() {
		currentTenantId();
		return jobs.handlers();
	}

	/**
	 * 分页查询本租户的普通任务。
	 * @param name 名称筛选，空串表示全部
	 * @param enabled 启用状态，null 表示全部
	 * @param current 页码，从 1 开始
	 * @param size 每页条数，取值 1 到 100
	 * @return 任务分页
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 分页条件无效
	 */
	public JobPage<JobView> tasks(String name, Boolean enabled, int current, int size) {
		return jobs.page(currentTenantId(), name, enabled, current, size);
	}

	/**
	 * 创建暂停状态的普通任务。
	 * @param request 通过校验的任务定义
	 * @return 新任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 */
	public JobView create(JobRequest request) {
		Long tenant = currentTenantId();
		jobs.requireGenericHandler(request.handler());
		return jobs.create(tenant, request);
	}

	/**
	 * 修改普通任务的计划和参数。
	 * @param id 任务 UUID
	 * @param request 通过校验的任务定义
	 * @return 更新后的任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public JobView update(String id, JobRequest request) {
		Long tenant = requireManageableTask(id);
		jobs.requireGenericHandler(request.handler());
		return jobs.update(tenant, id, request);
	}

	/**
	 * 删除普通任务。
	 * @param id 任务 UUID
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public void delete(String id) {
		jobs.delete(requireManageableTask(id), id);
	}

	/**
	 * 启用普通任务调度。
	 * @param id 任务 UUID
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public void enable(String id) {
		jobs.enable(requireManageableTask(id), id);
	}

	/**
	 * 暂停普通任务调度。
	 * @param id 任务 UUID
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public void pause(String id) {
		jobs.pause(requireManageableTask(id), id);
	}

	/**
	 * 手动触发一次普通任务。
	 * @param id 任务 UUID
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public void run(String id) {
		jobs.runNow(requireManageableTask(id), id);
	}

	/**
	 * 分页查询本租户普通任务的执行日志。
	 * @param jobId 任务 UUID，空串表示全部
	 * @param name 名称筛选，空串表示全部
	 * @param status 执行状态，空串表示全部
	 * @param current 页码，从 1 开始
	 * @param size 每页条数，取值 1 到 100
	 * @return 执行日志分页
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 分页条件无效
	 */
	public JobPage<JobExecutionLog> logs(String jobId, String name, String status, int current, int size) {
		currentTenantId();
		return jobs.logs(jobId, name, status, current, size);
	}

	/**
	 * 删除本租户普通任务的一条已结束执行日志。
	 * @param id 执行日志 UUID
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 记录标识无效、记录不存在或任务尚未结束
	 */
	public void deleteLog(String id) {
		currentTenantId();
		validateId(id);
		jobs.deleteLog(id);
	}

	/** 校验普通任务的归属与处理器，返回后续写操作必须沿用的租户。 */
	private Long requireManageableTask(String id) {
		Long tenant = currentTenantId();
		validateId(id);
		jobs.requireGenericHandler(jobs.get(tenant, id).handler());
		return tenant;
	}

	private static void validateId(String id) {
		if (!id.matches("[a-fA-F0-9-]{36}")) {
			throw new IllegalArgumentException("无效的任务或记录标识");
		}
	}

	/**
	 * 取得登录用户的租户 ID，并要求它与请求头 TENANT-ID 解析出的租户上下文一致，
	 * 这样执行日志可以交给 MyBatis-Plus 租户插件按上下文隔离。
	 * @return 当前租户 ID
	 * @throws AccessDeniedException 请求缺少已登录的租户用户，或请求租户与登录租户不一致
	 */
	public static Long currentTenantId() {
		FrameUser user = SecurityUtils.getUser();
		if (Objects.isNull(user) || Objects.isNull(user.getTenantId())) {
			throw new AccessDeniedException("任务管理需要已登录的租户用户");
		}
		if (!user.getTenantId().equals(TenantContextHolder.getTenantId())) {
			throw new AccessDeniedException("请求租户与登录租户不一致");
		}
		return user.getTenantId();
	}

}
