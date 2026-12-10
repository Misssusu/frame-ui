package com.shiwensoft.frame.aigc.service;

import java.util.List;
import java.util.Map;

import com.shiwensoft.frame.aigc.dto.AiAutomationForm;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.job.handler.JobContext;

public interface AutomationService {

	List<Map<String, String>> skills();

	void save(AiAutomationForm form, boolean create);

	/**
	 * 删除本租户的自动化任务，停止后续定时触发；已入队和执行中的记录继续执行，执行历史和产物文件保留。
	 * @param id 自动化任务 ID
	 * @throws org.springframework.security.access.AccessDeniedException 调用者不是已登录的本租户用户
	 * @throws org.springframework.dao.EmptyResultDataAccessException 任务不存在、属于其他租户或不是自动化任务
	 * @throws IllegalStateException 调度器正在触发该任务
	 */
	void delete(String id);

	long toggle(String id, boolean enable);

	void manual(String id);

	void rerun(String id);

	/**
	 * 取消本租户等待中或执行中的记录；执行中的 Agent 最迟一个轮询周期后停止。
	 * @param id 执行记录 ID
	 * @throws org.springframework.security.access.AccessDeniedException 调用者不是已登录的本租户用户
	 * @throws IllegalStateException 记录不存在、属于其他租户或已结束
	 */
	void cancel(String id);

	R<?> trigger(JobContext context);

	Map<String, Object> page(boolean history, String name, String taskId, String status, int current, int size);

	Map<String, Object> detail(String id);

	record Download(String name, byte[] content) {}

	Download download(String run, String file);
}
