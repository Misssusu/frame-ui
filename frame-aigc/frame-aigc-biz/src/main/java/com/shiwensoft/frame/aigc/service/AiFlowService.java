package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.dto.AiFlowDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowEvent;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.common.core.util.R;
import jakarta.servlet.http.HttpServletResponse;
import reactor.core.publisher.Flux;

/**
 * AI流程服务接口
 * <p>
 * 提供AI流程的编排、执行、导出等功能，基于LiteFlow实现流程编排， 支持多种AI组件的组合使用（如LLM、知识库检索、函数调用等）
 * </p>
 *
 * @author frame
 * @date 2026-04-24
 */
public interface AiFlowService extends IService<AiFlowEntity> {

	/**
	 * 批量删除流程，并在删除成功后清理对应可见范围；两步在同一事务内执行，异常时回滚。
	 * @param ids 待删除的流程 ID；为 null 或空列表时不执行删除
	 * @return 流程批量删除的结果；参数为空或删除未成功时返回 false
	 */
	boolean removeFlows(java.util.List<Long> ids);


	/**
	 * 分页查询当前用户可见的流程。
	 *
	 * @param page 分页参数
	 * @param aiFlow 查询条件
	 * @return 分页结果
	 */
	Page<AiFlowEntity> getAiFlowPage(Page<AiFlowEntity> page, AiFlowEntity aiFlow);

	/**
	 * 查询流程详情，包含可见用户。
	 *
	 * @param aiFlow 查询条件
	 * @return 流程详情
	 */
	R getAiFlow(AiFlowEntity aiFlow);

	/**
	 * 查询公开流程信息。
	 *
	 * @param flowId 流程ID
	 * @return 流程信息
	 */
	R getFlowById(Long flowId);

	/**
	 * 新增流程。
	 *
	 * @param aiFlowDTO 流程参数
	 * @return 保存结果
	 */
	R saveFlow(AiFlowDTO aiFlowDTO);

	/**
	 * 修改流程。
	 *
	 * @param aiFlowDTO 流程参数
	 * @return 修改结果
	 */
	R updateFlow(AiFlowDTO aiFlowDTO);

	/**
	 * 执行AI流程。
	 * <p>
	 * 非流式接口始终返回完整执行结果，不再根据请求参数动态返回 SSE 对象。
	 * </p>
	 *
	 * @param executeDTO 流程执行参数（包含输入数据、执行模式等）
	 * @return 流程执行结果
	 */
	R<AiFlowExecuteResult> executeFlow(AiFlowExecuteDTO executeDTO);

	/**
	 * 流式执行AI流程。
	 *
	 * @param executeDTO 流程执行参数
	 * @return 流程事件流
	 */
	Flux<AiFlowEvent> streamFlow(AiFlowExecuteDTO executeDTO);

	/**
	 * 执行AI流程（内部强类型返回）
	 * <p>
	 * 供流程节点嵌套调用，统一返回流程执行结果对象，不包装HTTP响应
	 * </p>
	 *
	 * @param executeDTO 流程执行参数
	 * @return 流程执行结果
	 */
	AiFlowExecuteResult executeFlowInternal(AiFlowExecuteDTO executeDTO);

	/**
	 * 执行AI流程（内部强类型返回），使用指定输出 Sink。
	 * @param executeDTO 流程执行参数
	 * @param sink 输出 Sink
	 * @return 流程执行结果
	 */
	AiFlowExecuteResult executeFlowInternal(AiFlowExecuteDTO executeDTO, FlowOutputSink sink);

	/**
	 * 复制流程
	 * <p>
	 * 创建现有流程的副本，便于基于已有流程创建新的流程
	 * </p>
	 *
	 * @param id 原流程ID
	 * @return 复制结果，包含新流程信息
	 */
	R copyFlow(Long id);

	/**
	 * 导出流程
	 * <p>
	 * 将流程定义导出为文件，支持流程的备份和迁移
	 * </p>
	 *
	 * @param id 流程ID
	 * @param response HTTP响应对象，用于文件下载
	 */
	void exportFlow(Long id, HttpServletResponse response);

}
