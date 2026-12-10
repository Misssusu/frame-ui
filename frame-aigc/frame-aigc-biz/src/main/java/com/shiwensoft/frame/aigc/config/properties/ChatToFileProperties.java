package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat to File 配置
 *
 * @author frame
 * @date 2026/04/09
 */
@Data
public class ChatToFileProperties {

    /**
     * 是否启用 Chat to File 重构链路
     */
    private boolean enabled = true;

    /**
     * 单次最多处理文件数量
     */
    private int maxFiles = 10;

    /**
     * 意图分类配置
     */
    private IntentClassifierProperties intentClassifier = new IntentClassifierProperties();

    /**
     * 全局理解配置
     */
    private GlobalSummaryProperties globalSummary = new GlobalSummaryProperties();

    @Data
    public static class IntentClassifierProperties {

        /**
         * 是否启用意图分类
         */
        private boolean enabled = true;

        /**
         * 返回标签数量
         */
        private int topK = 1;

        /**
         * 最低相似度阈值
         */
        private double minScore = 0.5D;

        /**
         * 精准问答示例
         */
        private List<String> preciseQaExamples = new ArrayList<>(List.of(
                "第三章讲了什么",
                "合同里的付款条款是什么",
                "这个文档中关于违约责任怎么写的"
        ));

        /**
         * 全局理解示例
         */
        private List<String> globalSummaryExamples = new ArrayList<>(List.of(
                "帮我总结这个文档",
                "给我列出所有要点",
                "这些文件的核心观点是什么"
        ));

    }

    @Data
    public static class GlobalSummaryProperties {

        /**
         * 全局理解上下文最大字符数
         */
        private int maxContextChars = 20000;

    }

}
