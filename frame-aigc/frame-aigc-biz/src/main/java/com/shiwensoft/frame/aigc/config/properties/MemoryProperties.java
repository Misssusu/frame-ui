package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

/**
 * frame 全局长期记忆配置。
 *
 * @author frame
 * @date 2026/06/26
 */
@Data
public class MemoryProperties {

    /**
     * mem0 长期记忆供应商标识。
     */
    public static final String PROVIDER_MEM0 = "mem0";

    /**
     * Evermind 长期记忆供应商标识。
     */
    public static final String PROVIDER_EVERMIND = "evermind";

    /**
     * 是否在普通聊天中启用长期记忆。
     */
    private boolean enabled = false;

    /**
     * 全局长期记忆供应商：mem0 / evermind。
     */
    private String provider = PROVIDER_MEM0;

    /**
     * mem0 REST 服务地址。
     */
    private String baseUrl = "https://api.mem0.ai";

    /**
     * mem0 REST 服务访问令牌。
     */
    private String token;

    /**
     * 连接超时时间，单位毫秒。
     */
    private int connectTimeout = 5000;

    /**
     * 读取超时时间，单位毫秒。
     */
    private int readTimeout = 120000;

    /**
     * 每轮聊天最多召回的长期记忆条数。
     */
    private int maxResults = 3;

    /**
     * 长期记忆异常是否阻断主聊天流程。
     */
    private boolean failFast = false;

    /**
     * Evermind 长期记忆配置。
     */
    private EvermindProperties evermind = new EvermindProperties();

    /**
     * Evermind 长期记忆配置。
     */
    @Data
    public static class EvermindProperties {

        /**
         * Evermind Cloud 托管模式。
         */
        public static final String MODE_CLOUD = "cloud";

        /**
         * Evermind OSS 私有化模式。
         */
        public static final String MODE_OSS = "oss";

        /**
         * Evermind 本地私有化模式别名，兼容历史配置。
         */
        public static final String MODE_LOCAL = "local";

        /**
         * Evermind 运行形态：cloud / oss / local。
         */
        private String mode = MODE_CLOUD;

        /**
         * Evermind REST 服务地址。
         */
        private String baseUrl = "https://api.evermind.ai";

        /**
         * Evermind REST 服务访问令牌。
         */
        private String token;

        /**
         * 检索方式：keyword / vector / hybrid / agentic。
         */
        private String method = "hybrid";

        /**
         * 写入后是否立即触发记忆抽取。
         */
        private boolean flushAfterWrite = true;

        /**
         * OSS 私有化应用标识。
         */
        private String appId = "default";

        /**
         * OSS 私有化项目标识。
         */
        private String projectId = "default";

    }

}
