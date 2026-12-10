package com.shiwensoft.frame.flow.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.flow.dto.FlowDraftDTO;
import com.shiwensoft.frame.flow.entity.FlowDraft;

/** 个人流程草稿服务；所有操作同时限定租户和用户，保存不部署或启动流程。 */
public interface IFlowDraftService extends IService<FlowDraft> {

	/**
	 * 保存草稿，使用乐观锁版本号防止多窗口覆盖。
	 * @param tenant 当前租户
	 * @param user 当前用户
	 * @param draft 已通过注解校验的草稿；首次保存 id 为空、revision 为 0
	 * @return 保存后的草稿（包括新的版本号）
	 * @throws IllegalArgumentException 内容超过 1 MB 或不是 JSON 对象
	 * @throws IllegalStateException 草稿不存在、无权访问或版本冲突
	 */
	FlowDraft saveDraft(long tenant, long user, FlowDraftDTO draft);

	/**
	 * 读取当前用户的草稿。
	 * @param tenant 当前租户
	 * @param user 当前用户
	 * @param id 草稿 ID
	 * @return 草稿详情，包含内容 JSON
	 * @throws IllegalStateException 草稿不存在或不属于当前用户
	 */
	FlowDraft getDraft(long tenant, long user, String id);

	/**
	 * 分页查询个人草稿摘要，不返回内容 JSON。
	 * @param page 分页参数，受全局分页上限约束
	 * @param tenant 当前租户
	 * @param user 当前用户
	 * @param kind DESIGN 或 APPLICATION
	 * @param flowId 可选的流程 ID，为 null 时查询全部流程
	 * @return 按更新时间倒序的草稿分页，payload 为 null
	 */
	IPage<FlowDraft> pageDraft(Page<FlowDraft> page, long tenant, long user, String kind, String flowId);

	/**
	 * 按版本删除自己的草稿，版本冲突时不删除。
	 * @param tenant 当前租户
	 * @param user 当前用户
	 * @param id 草稿 ID
	 * @param revision 打开时的版本号
	 * @return 是否成功删除
	 */
	boolean removeDraft(long tenant, long user, String id, long revision);

}
