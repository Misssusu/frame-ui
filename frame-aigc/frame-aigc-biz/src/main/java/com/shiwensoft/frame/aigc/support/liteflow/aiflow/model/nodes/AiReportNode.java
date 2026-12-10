package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

/**
 * AI 报告节点 用于在工作流中调用已有 AI 报告模板生成 Word 文件并返回文件 URL
 *
 * @author frame
 * @date 2026/05/13
 */
@Data
public class AiReportNode {

    /**
     * 报告模板 ID
     */
    private Long reportId;

    /**
     * 报告模板标题
     */
    private String reportTitle;

    /**
     * AI 模型标识
     */
    private String model;

    /**
     * 生成提示词，支持变量模板
     */
    private String prompt;

    /**
     * 是否开启 AI 润色
     */
    private String polish;

}
