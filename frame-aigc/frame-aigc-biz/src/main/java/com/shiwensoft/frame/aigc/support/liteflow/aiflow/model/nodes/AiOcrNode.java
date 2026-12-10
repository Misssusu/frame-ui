package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

import java.util.List;

/**
 * AI OCR识别节点 用于在工作流中执行图像文字识别操作 imageUrl 从节点的 inputParams 中获取，不在此配置
 *
 * @author frame
 * @date 2025/01/25
 */
@Data
public class AiOcrNode {

    /**
     * OCR模板ID 对应系统中配置的OCR识别模板标识
     */
    private String ocrId;

    /**
     * OCR模板名称 用于显示和标识OCR模板
     */
    private String ocrTitle;

    /**
     * 高阶解析开关 0-关闭 1-开启 开启后使用聊天模型进行高级内容解析
     */
    private String higherAnalyze;

    /**
     * 聊天模型名称
     */
    private String chatModelName;

    /**
     * 视觉模型名称
     */
    private String visionModelName;

    /**
     * OCR 输出字段定义，来源于 OCR 模板 markerList，用于前端向下游节点展开 result.xxx 候选变量
     */
    private List<OcrField> ocrFields;

    /**
     * OCR 输出字段定义
     */
    @Data
    public static class OcrField {

        /**
         * 字段名称
         */
        private String name;

        /**
         * 字段类型
         */
        private String type;

        /**
         * 字段描述
         */
        private String description;

    }

}
