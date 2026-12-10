package com.shiwensoft.frame.aigc.config;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.AiFlowChainBuilder;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.AiLiteFlowProcessor;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * AI Flow LiteFlow 配置类
 * <p>
 * 基于 LiteFlow 2.16.0 实现的 AI 工作流执行引擎配置
 * <p>
 * 核心组件说明:
 * <ul>
 *   <li>{@link AiLiteFlowProcessor} - LiteFlow 执行入口，标记为 @Primary 替代原 DFS 引擎</li>
 *   <li>{@link AiFlowChainBuilder} - JSON DSL 到 LiteFlow EL 表达式转换器</li>
 * </ul>
 * <p>
 * LiteFlow 节点组件 (21个):
 * <ul>
 *   <li>控制流: StartNodeCmp, EndNodeCmp, SwitchNodeCmp, LoopNodeCmp, QuestionNodeCmp</li>
 *   <li>AI 能力 (流式): LlmNodeCmp, RagNodeCmp, McpNodeCmp, OcrNodeCmp</li>
 *   <li>AI 能力 (非流式): StructuredNodeCmp, DocumentParserNodeCmp</li>
 *   <li>集成: HttpNodeCmp, DbNodeCmp, CodeNodeCmp, TextNodeCmp, NoticeNodeCmp</li>
 * </ul>
 * <p>
 * DSL 到 EL 转换规则:
 * <ul>
 *   <li>顺序节点: THEN(a, b, c)</li>
 *   <li>SWITCH/QUESTION 分支: SWITCH(node).TO(branch0, branch1, ...)</li>
 *   <li>LOOP 循环: FOR(node).DO(THEN(children))</li>
 * </ul>
 * <p>
 * 注意事项:
 * <ul>
 *   <li>所有组件使用 @LiteflowComponent 注解注册</li>
 *   <li>LiteFlow 节点 ID 格式: aiflow_{nodeType}_{nodeId}</li>
 *   <li>AiFlowContext 继承 FlowContextHolder 保持完整流式处理能力</li>
 * </ul>
 *
 * @author frame
 * @date 2025/12/19
 * @see AiLiteFlowProcessor
 * @see AiFlowChainBuilder
 */
@Configuration
@Import({ AiLiteFlowProcessor.class, AiFlowChainBuilder.class })
public class AiFlowLiteFlowConfiguration {

	// 所有 LiteFlow 组件已通过 @LiteflowComponent 和 @Service 注解自动注册
	// 此配置类主要用于:
	// 1. 文档说明 AI Flow LiteFlow 集成架构
	// 2. 显式导入核心组件确保加载顺序
	// 3. 未来可扩展的配置 Bean 定义

}
