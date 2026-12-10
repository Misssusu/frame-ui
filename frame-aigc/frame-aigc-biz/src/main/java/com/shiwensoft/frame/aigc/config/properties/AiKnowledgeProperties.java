package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.cloud.context.config.annotation.RefreshScope;

/**
 * @author frame
 * @date 2024/3/26
 * <p>
 * AI 知识库配置
 */
@Data
@RefreshScope
@ConfigurationProperties("pig.ai")
public class AiKnowledgeProperties {

    /**
     * 默认会话窗口大小
     */
    int chatHistoryWindowSize = 5;

    /**
     * Gitee 配置
     */
    @NestedConfigurationProperty
    GiteeIssueApiProperties gitee = new GiteeIssueApiProperties();

    /**
     * 是否启用
     */
    private boolean enabled;

    /**
     * 是否显示日志
     */
    private boolean showLog;

    /**
     * 最大重试次数
     */
    private int maxRetry = 1;

    /**
     * 连接超时时间
     */
    private int connectTimeout = 100;

    /**
     * 读取超时时间
     */
    private int readTimeout = 100;

    /**
     * 总结内容最大长度
     */
    private Integer maxSummary = 3000;

    /**
     * 后缀
     */
    private String suffixPrompt;

    /**
     * 图形数量限制
     */
    private Integer graphLimit = 100;

    /**
     * 是否显示相似问题
     */
    private boolean showSimilarQuestions = true;

    /**
     * CNOCR
     */
    @NestedConfigurationProperty
    private CnOCRProperties cnocr = new CnOCRProperties();

    /**
     * PaddleOCR VL 1.5 版面解析
     */
    @NestedConfigurationProperty
    private PPOcrProperties ppocr = new PPOcrProperties();

    /**
     * unstructured 解析配置
     */
    @NestedConfigurationProperty
    private UnstructuredProperties unstructured;

    /**
     * Siliconflow 图像
     */
    @NestedConfigurationProperty
    private SiliconflowProperties silicon;

    /**
     * 连接
     */
    @NestedConfigurationProperty
    private AiConnectionProperties connection = new AiConnectionProperties();

    /**
     * 默认模型
     */
    @NestedConfigurationProperty
    private DefaultModelProperties defaultModel = new DefaultModelProperties();

    /**
     * 小米物联
     */
    @NestedConfigurationProperty
    private MiIotProperties miIot = new MiIotProperties();

    /**
     * mineru 服务地址
     */
    @NestedConfigurationProperty
    private MineruProperties mineru = new MineruProperties();

    /**
     * 网络搜索
     */
    @NestedConfigurationProperty
    private WebSearchProperties webSearch = new WebSearchProperties();

    /**
     * 视觉
     */
    @NestedConfigurationProperty
    private AiVisionProperties vision = new AiVisionProperties();

    /**
     * 全文搜索
     */
    @NestedConfigurationProperty
    private FullTextSearchProperties fullTextSearch = new FullTextSearchProperties();

    /**
     * 简单内存搜索
     */
    @NestedConfigurationProperty
    private SimpleInMemorySearchProperties inMemorySearch = new SimpleInMemorySearchProperties();

    /**
     * 本地 Zvec 存储配置
     */
    @NestedConfigurationProperty
    private ZvecStoreProperties zvec = new ZvecStoreProperties();

    /**
     * 全局长期记忆配置
     */
    @NestedConfigurationProperty
    private MemoryProperties memory = new MemoryProperties();

    /**
     * Chat to File 配置
     */
    @NestedConfigurationProperty
    private ChatToFileProperties chatToFile = new ChatToFileProperties();

    /**
     * SenseVoice 语音识别
     */
    @NestedConfigurationProperty
    private SenseVoiceProperties senseVoice = new SenseVoiceProperties();

    /**
     * CosyVoice 语音合成
     */
    @NestedConfigurationProperty
    private CosyVoiceProperties cosyVoice = new CosyVoiceProperties();

    /**
     * 微信 iLink Bot 配置
     */
    @NestedConfigurationProperty
    private ILinkProperties ilink = new ILinkProperties();

}
