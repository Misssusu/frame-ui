package com.shiwensoft.frame.aigc.support.liteflow.document.context;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import lombok.Data;
import lombok.experimental.FieldNameConstants;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 文档处理 LiteFlow 上下文
 * <p>
 * 在 LiteFlow 流程中传递文档处理的状态和数据
 * 包含输入参数、处理状态、中间结果等信息
 *
 * @author frame
 * @date 2025/12/18
 */
@Data
@FieldNameConstants
public class DocumentContext {

    // ==================== 输入参数 ====================

    private Long tenantId;

    /**
     * 文档ID（重试或回调场景使用）
     */
    private Long documentId;

    /**
     * 知识库ID
     */
    private Long datasetId;

    /**
     * 来源类型（UPLOAD/TEXT/QA/URL/MANUAL_QA）
     */
    private String sourceType;

    /**
     * 原始输入（文档DTO）
     */
    private AiDocumentDTO inputPayload;

    // ==================== 处理状态 ====================

    /**
     * 当前处理状态
     */
    private SliceStatusEnums state;

    /**
     * 当前阶段名称
     */
    private String currentStage;

    /**
     * 阶段开始时间
     */
    private Long stageStartTime;

    /**
     * 处理事件列表
     */
    private List<ProcessEvent> events = new ArrayList<>();

    // ==================== 中间结果 ====================

    /**
     * 文档实体
     */
    private AiDocumentEntity documentEntity;

    /**
     * 知识库配置
     */
    private AiDatasetEntity datasetEntity;

    /**
     * 解析后的原始文本
     */
    private String rawContent;

    /**
     * 已解析好的切片内容列表
     */
    private List<String> contentList = new ArrayList<>();

    /**
     * 切片列表
     */
    private List<AiSliceEntity> slices = new ArrayList<>();

    /**
     * 摘要
     */
    private String summary;

    /**
     * 标签列表
     */
    private List<String> tags = new ArrayList<>();

    // ==================== 解析相关 ====================

    /**
     * 选中的解析器类型
     */
    private String parserType;

    /**
     * 异步任务ID（OCR/AI解析）
     */
    private String asyncTaskId;

    /**
     * 解析状态
     */
    private FileParserStatusEnums parseStatus;

    /**
     * 解析错误信息
     */
    private String parseError;

    /**
     * 文件输入流（临时持有）
     */
    private transient InputStream fileInputStream;

    /**
     * 文件扩展名
     */
    private String fileExtName;

    // ==================== QA 相关 ====================

    /**
     * QA 问答对列表（Excel QA 或手动录入）
     */
    private List<QaItem> qaList = new ArrayList<>();

    /**
     * 待更新的切片（用于切片更新流程）
     */
    private AiSliceEntity updateSlice;

    // ==================== 流程状态 ====================

    /**
     * 流程开始时间
     */
    private Long flowStartTime = System.currentTimeMillis();

    /**
     * 流程是否完成
     */
    private boolean flowCompleted = false;

    /**
     * 流程是否成功
     */
    private boolean flowSuccess = false;

    // ==================== 方法 ====================

    /**
     * 标记阶段开始
     *
     * @param stageName 阶段名称
     */
    public void markStageStart(String stageName) {
        this.currentStage = stageName;
        this.stageStartTime = System.currentTimeMillis();
    }

    /**
     * 标记阶段结束
     *
     * @param stageName 阶段名称
     * @param success   是否成功
     */
    public void markStageEnd(String stageName, boolean success) {
        long duration = System.currentTimeMillis() - stageStartTime;
        ProcessEvent event = new ProcessEvent();
        event.setDocumentId(documentId);
        event.setStage(stageName);
        event.setSuccess(success);
        event.setDuration(duration);
        event.setTimestamp(LocalDateTime.now());
        events.add(event);
    }

    /**
     * 判断是否为异步解析器
     *
     * @return 是否为异步解析器
     */
    public boolean isAsyncParser() {
        return FileParserStatusEnums.AI_PARSING.equals(parseStatus)
                || FileParserStatusEnums.OCR_PARSING.equals(parseStatus)
                || FileParserStatusEnums.ASYNC_PARSING.equals(parseStatus);
    }

    /**
     * 判断解析是否成功
     *
     * @return 解析是否成功
     */
    public boolean isParseSuccess() {
        return FileParserStatusEnums.PARSE_SUCCESS.equals(parseStatus);
    }

    /**
     * 获取文档状态用于重试路由
     *
     * @return 重试路由标识
     */
    public String getRetryRouteKey() {
        if (state == null || documentEntity == null) {
            return "completed";
        }

        String sliceStatus = documentEntity.getSliceStatus();
        if (SliceStatusEnums.FAILED.getStatus().equals(sliceStatus)
                || SliceStatusEnums.AI_PARSING.getStatus().equals(sliceStatus)
                || SliceStatusEnums.OCR_PARSING.getStatus().equals(sliceStatus)
                || SliceStatusEnums.ASYNC_PARSING.getStatus().equals(sliceStatus)) {
            return "needParse";
        }

        if (SliceStatusEnums.UNSLICED.getStatus().equals(sliceStatus)) {
            return "needChunk";
        }

        // 检查切片是否已向量化
        if (slices != null && slices.stream()
                .anyMatch(s -> SliceStatusEnums.UNSLICED.getStatus().equals(s.getSliceStatus()))) {
            return "needEmbed";
        }

        return "completed";
    }

    /**
     * 标记流程结束
     *
     * @param success 是否成功
     */
    public void markFlowEnd(boolean success) {
        this.flowCompleted = true;
        this.flowSuccess = success;
    }

    /**
     * 设置解析成功标记
     *
     * @param success 是否成功
     */
    public void setParseSuccess(boolean success) {
        this.parseStatus = success ? FileParserStatusEnums.PARSE_SUCCESS : FileParserStatusEnums.PARSE_FAIL;
    }

    /**
     * 获取流程总耗时
     *
     * @return 耗时（毫秒）
     */
    public long getDuration() {
        return System.currentTimeMillis() - flowStartTime;
    }

    /**
     * 获取阶段状态汇总
     *
     * @return 阶段状态字符串
     */
    public String getStageStatus() {
        StringBuilder sb = new StringBuilder();
        for (ProcessEvent event : events) {
            sb.append(event.getStage())
                    .append(":")
                    .append(event.getSuccess() ? "OK" : "FAIL")
                    .append("(")
                    .append(event.getDuration())
                    .append("ms) ");
        }
        return sb.toString().trim();
    }

    /**
     * 获取阶段状态的JSON格式（用于持久化）
     *
     * @return JSON字符串
     */
    public String getStageStatusJson() {
        if (CollUtil.isEmpty(events)) {
            return null;
        }
        return JSONUtil.toJsonStr(events);
    }

    /**
     * 处理事件记录
     */
    @Data
    public static class ProcessEvent {

        /**
         * 文档ID
         */
        private Long documentId;

        /**
         * 阶段名称
         */
        private String stage;

        /**
         * 是否成功
         */
        private Boolean success;

        /**
         * 耗时（毫秒）
         */
        private Long duration;

        /**
         * 时间戳
         */
        private LocalDateTime timestamp;

    }

    /**
     * QA 问答对
     */
    @Data
    public static class QaItem {

        /**
         * 主问题
         */
        private String question;

        /**
         * 答案
         */
        private String answer;

        /**
         * 相似问法列表
         */
        private List<String> similarQuestions;

    }

}
