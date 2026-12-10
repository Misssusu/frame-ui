package com.shiwensoft.frame.aigc.support.liteflow.document;

/**
 * 文档处理 LiteFlow 节点常量
 * <p>
 * 定义所有文档处理流程中使用的节点ID
 *
 * @author frame
 * @date 2025/12/18
 */
public interface DocumentNodeConstants {

    // ==================== 流程名称 ====================

    /**
     * 文件上传处理流程
     */
    String CHAIN_UPLOAD_DOCUMENT = "uploadDocumentChain";

    /**
     * 文本/URL 录入流程
     */
    String CHAIN_TEXT_INPUT = "textInputChain";

    /**
     * Excel QA 导入流程
     */
    String CHAIN_EXCEL_QA = "excelQaChain";

    /**
     * 手动问答录入流程
     */
    String CHAIN_MANUAL_QA = "manualQaChain";

    /**
     * 手动问答更新流程
     */
    String CHAIN_UPDATE_MANUAL_QA = "updateManualQaChain";

    /**
     * 异步解析回调流程
     */
    String CHAIN_ASYNC_CALLBACK = "asyncParseCallbackChain";

    /**
     * 重试流程
     */
    String CHAIN_RETRY_DOCUMENT = "retryDocumentChain";

    /**
     * 手动问答重试流程
     */
    String CHAIN_RETRY_MANUAL_QA = "retryManualQaChain";

    /**
     * Excel QA 重试流程
     */
    String CHAIN_RETRY_EXCEL_QA = "retryExcelQaChain";

    /**
     * 切片更新流程
     */
    String CHAIN_UPDATE_SLICE = "updateSliceChain";

    // ==================== Ingest 阶段 ====================

    /**
     * 接收文档 - 文件上传
     */
    String INGEST_DOCUMENT = "ingestDocument";

    /**
     * 接收文档 - 文本录入
     */
    String INGEST_TEXT = "ingestText";

    /**
     * 接收文档 - Excel QA
     */
    String INGEST_EXCEL_QA = "ingestExcelQa";

    /**
     * 接收文档 - 手动问答
     */
    String INGEST_MANUAL_QA = "ingestManualQa";

    // ==================== Parse 阶段 ====================

    /**
     * 选择解析器
     */
    String SELECT_PARSER = "selectParser";

    /**
     * 解析文档
     */
    String PARSE_DOCUMENT = "parseDocument";

    /**
     * 提交异步任务
     */
    String SUBMIT_ASYNC_TASK = "submitAsyncTask";

    /**
     * 解析 Excel QA
     */
    String PARSE_EXCEL_QA = "parseExcelQa";

    /**
     * 应用解析结果（异步回调）
     */
    String APPLY_PARSE_RESULT = "applyParseResult";

    // ==================== Chunk 阶段 ====================

    /**
     * 切片文档
     */
    String CHUNK_DOCUMENT = "chunkDocument";

    /**
     * 创建 QA 切片
     */
    String CREATE_QA_SLICES = "createQaSlices";

    // ==================== Enrich 阶段 ====================

    /**
     * 生成摘要
     */
    String SUMMARY_DOCUMENT = "summaryDocument";

    /**
     * 生成标签
     */
    String TAG_DOCUMENT = "tagDocument";

    // ==================== Embed 阶段 ====================

    /**
     * 向量化切片
     */
    String EMBED_SLICES = "embedSlices";

    // ==================== 状态标记 ====================

    /**
     * 标记解析中
     */
    String MARK_PARSING = "markParsing";

    /**
     * 标记完成
     */
    String MARK_COMPLETED = "markCompleted";

    /**
     * 标记失败
     */
    String MARK_FAILED = "markFailed";

    // ==================== 条件判断 ====================

    /**
     * 是否异步解析器
     */
    String IS_ASYNC_PARSER = "isAsyncParser";

    /**
     * 解析是否成功
     */
    String PARSE_SUCCESS = "parseSuccess";

    /**
     * 文档状态（用于重试路由）
     */
    String DOCUMENT_STATE = "documentState";

    // ==================== 辅助节点 ====================

    /**
     * 加载文档
     */
    String LOAD_DOCUMENT = "loadDocument";

    /**
     * 清除历史状态
     */
    String CLEAR_PREVIOUS_STATE = "clearPreviousState";

    /**
     * 校验 QA 模式
     */
    String VALIDATE_QA_MODE = "validateQaMode";

    /**
     * 从切片加载 QA 数据
     */
    String LOAD_QA_FROM_SLICES = "loadQaFromSlices";

    // ==================== 重试子流程 ====================

    /**
     * 需要重新解析
     */
    String NEED_PARSE = "needParse";

    /**
     * 需要重新切片
     */
    String NEED_CHUNK = "needChunk";

    /**
     * 需要重新向量化
     */
    String NEED_EMBED = "needEmbed";

    /**
     * 根据切片加载文档
     */
    String LOAD_DOCUMENT_BY_SLICE = "loadDocumentBySlice";

    /**
     * 更新切片数据
     */
    String UPDATE_SLICE_DATA = "updateSliceData";

    // ==================== 阶段名称（用于日志追踪） ====================

    /**
     * 接收阶段
     */
    String STAGE_INGEST = "ingest";

    /**
     * 解析阶段
     */
    String STAGE_PARSE = "parse";

    /**
     * 应用解析结果阶段
     */
    String STAGE_APPLY_RESULT = "applyResult";

    /**
     * 切片阶段
     */
    String STAGE_CHUNK = "chunk";

    /**
     * 创建 QA 切片阶段
     */
    String STAGE_CREATE_QA_SLICES = "createQaSlices";

    /**
     * 向量化阶段
     */
    String STAGE_EMBED = "embed";

    /**
     * 摘要阶段
     */
    String STAGE_SUMMARY = "summary";

    /**
     * 标签阶段
     */
    String STAGE_TAG = "tag";

    /**
     * 更新切片阶段
     */
    String STAGE_UPDATE_SLICE = "updateSlice";

}
