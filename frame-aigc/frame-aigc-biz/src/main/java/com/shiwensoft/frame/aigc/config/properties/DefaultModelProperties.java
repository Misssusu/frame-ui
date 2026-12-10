package com.shiwensoft.frame.aigc.config.properties;

import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import lombok.Data;

/**
 * 默认模型配置属性
 *
 * @author frame
 * @date 2024/12/11
 */
@Data
public class DefaultModelProperties {

    /**
     * 默认使用的AI模型
     */
    private ModelSupportEnums model = ModelSupportEnums.GLM_4_7_FLASH;


    /**
     * 嵌入模型
     */
    private ModelSupportEnums embedModel = ModelSupportEnums.GITEE_QWEN3_EMBEDDING_8B;


    /**
     * 模型API基础地址
     */
    private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";

    /**
     * 嵌入服务基础URL
     */
    private String embedBaseUrl = "https://ai.gitee.com/v1";

    /**
     * API密钥（免费测试密钥）
     */
    private String apiKey = "9dfee4d072cf964f117403933da51242.1s1Tvn56OIGQkvmT";

    /**
     * 嵌入API密钥的请求地址
     */
    private String embedApiKey = "BTVXLJTTJCJURMFHY6BGAH1RZSUNPNAVSHWBQXZ5";


    /**
     * 维度
     */
    private Integer dimensions = 4096;

}
