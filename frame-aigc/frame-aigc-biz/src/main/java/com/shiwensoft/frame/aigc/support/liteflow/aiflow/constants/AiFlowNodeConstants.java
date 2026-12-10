package com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants;

/**
 * AI Flow LiteFlow 节点常量定义
 * <p>
 * 定义所有 AI Flow 节点的 LiteFlow 组件ID
 * 组件ID格式: aiflow_{nodeType}，用于 @LiteflowComponent 注解
 *
 * @author frame
 * @date 2025/12/19
 */
public interface AiFlowNodeConstants {

    // ==================== 控制流节点 ====================

    /**
     * 开始节点
     */
    String START = "aiflow_start";

    /**
     * 结束节点
     */
    String END = "aiflow_end";

    /**
     * 条件分支节点 (JavaScript 条件判断)
     */
    String SWITCH = "aiflow_switch";

    /**
     * Switch 分支守卫节点
     */
    String SWITCH_BRANCH_GUARD = "aiflow_switch_guard";

    /**
     * 空分支到达节点
     */
    String BRANCH_ARRIVAL = "aiflow_branch_arrival";

    /**
     * Switch 并行分支生命周期节点
     */
    String PARALLEL_BRANCH_LIFECYCLE = "aiflow_parallel_branch_lifecycle";

    /**
     * 变量聚合节点
     */
    String VARIABLE_AGGREGATOR = "aiflow_variableaggregator";

    /**
     * 循环节点
     */
    String LOOP = "aiflow_loop";

    /**
     * 问答分类节点 (LLM 智能分类)
     */
    String QUESTION = "aiflow_question";

    // ==================== AI 能力节点 (流式) ====================

    /**
     * 大语言模型节点
     */
    String LLM = "aiflow_llm";

    /**
     * 知识库检索增强生成节点
     */
    String RAG = "aiflow_rag";

    /**
     * MCP 工具调用节点
     */
    String MCP = "aiflow_mcp";

    /**
     * AI 问数节点
     */
    String AI_DATA = "aiflow_aidata";

    /**
     * OCR 图像识别节点
     */
    String OCR = "aiflow_ocr";

    // ==================== 多模态节点 ====================

    /**
     * 图像生成节点
     */
    String IMAGE_GEN = "aiflow_imagegen";

    /**
     * 语音生成节点
     */
    String VOICE_GEN = "aiflow_voicegen";

    // ==================== AI 能力节点 (非流式) ====================

    /**
     * 结构化输出节点 (JSON Schema)
     */
    String STRUCTURED = "aiflow_structured";

    /**
     * 文档解析节点
     */
    String DOCUMENT_PARSER = "aiflow_documentparser";

    // ==================== 集成节点 ====================

    /**
     * HTTP 请求节点
     */
    String HTTP = "aiflow_http";

    /**
     * 数据库操作节点
     */
    String DB = "aiflow_db";

    /**
     * 代码执行节点
     */
    String CODE = "aiflow_code";

    /**
     * 文本模板节点
     */
    String TEXT = "aiflow_text";

    /**
     * 通知发送节点
     */
    String NOTICE = "aiflow_notice";

    /**
     * Dify Workflow 节点
     * 用于调用外部 Dify 平台的 Workflow 能力
     */
    String DIFY = "aiflow_dify";

    /**
     * Coze Bot 节点
     * 用于调用 Coze 平台的 Bot 对话能力
     */
    String COZE = "aiflow_coze";

    /**
     * Skills 节点
     * 用于调用 Claude Agent SDK 的 Skills 能力
     */
    String SKILLS = "aiflow_skills";

    /**
     * 报告节点
     * 用于调用 AI 报告模板生成 Word 文件 URL
     */
    String REPORT = "aiflow_report";

    /**
     * 子智能体节点
     * 用于阻塞调用其他 AI Flow
     */
    String SUB_FLOW = "aiflow_subflow";

    // ==================== 节点类型映射前缀 ====================

    /**
     * LiteFlow 组件ID前缀
     */
    String PREFIX = "aiflow_";

    /**
     * 根据原始节点类型获取 LiteFlow 组件ID
     *
     * @param nodeType 原始节点类型 (如 "llm", "start")
     * @return LiteFlow 组件ID (如 "aiflow_llm", "aiflow_start")
     */
    static String getComponentId(String nodeType) {
        return PREFIX + nodeType.toLowerCase();
    }

    /**
     * 从 LiteFlow 组件ID解析原始节点类型
     *
     * @param componentId LiteFlow 组件ID
     * @return 原始节点类型
     */
    static String getNodeType(String componentId) {
        if (componentId != null && componentId.startsWith(PREFIX)) {
            return componentId.substring(PREFIX.length());
        }
        return componentId;
    }

}
