package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

/**
 * AI 问数节点配置。
 *
 * @author frame
 * @date 2026/07/08
 */
@Data
public class AiDataNode {

    /**
     * 问数数据集 ID。
     */
    private Long dataId;

    /**
     * 问数数据集名称。
     */
    private String datasetName;

    /**
     * AI 模型标识。
     */
    private String model;

    /**
     * 问数提示词，支持变量模板。
     */
    private String prompt;

}
