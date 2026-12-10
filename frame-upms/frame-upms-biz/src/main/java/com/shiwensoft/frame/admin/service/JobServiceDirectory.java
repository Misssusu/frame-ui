package com.shiwensoft.frame.admin.service;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** 为 UPMS 枚举启用 DB Job 的应用，并从当前注册分组解析健康的任务执行实例。 */
public interface JobServiceDirectory {

	/**
	 * 列出本地及已注册的 DB Job 服务。禁用服务发现时仅检查本地。
	 * @return 去重、按名称排序的服务名，未接入时为空列表
	 * @throws ResponseStatusException 已启用服务发现但无法完成目录查询
	 */
	List<String> services();

	/**
	 * 判断目标是否由同一进程内已启用的执行器处理。
	 * @param service 任务所属应用名
	 * @return 本地执行器与目标应用相符时为 true
	 */
	boolean local(String service);

	/**
	 * 按服务名查找目标执行器，仅选择带 DB Job 标记的健康实例。
	 * @param service 任务所属的注册服务名
	 * @return 接收本次请求的实例
	 * @throws IllegalStateException 目标没有可用执行器或未启用远端服务发现
	 * @throws ResponseStatusException 已启用服务发现但注册中心查询失败
	 */
	ServiceInstance resolve(String service);

}
