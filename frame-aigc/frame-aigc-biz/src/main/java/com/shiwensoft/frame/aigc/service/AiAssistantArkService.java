package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVideoCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVideoTaskDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;

import java.util.List;

/**
 * 火山引擎 ARK 特殊模型服务接口。
 * <p>
 * 统一封装火山引擎图片生成、视频生成以及文本/图片多模态嵌入能力，
 * 对业务层隐藏 SDK 请求组装、状态映射和异常转换等细节。
 * </p>
 *
 * @author frame
 * @date 2026/04/19
 */
public interface AiAssistantArkService {

	/**
     * 调用 ARK 图像生成接口。
     *
     * @param imageCompletionsDTO 图像生成业务参数，包含尺寸、参考图等信息
     * @param prompt 最终用于提交给模型的提示词
     * @param aiModelEntity 当前选中的 ARK 模型配置
     * @return 第三方返回的图片 URL 列表
	 */
    List<String> generateImages(AiImageCompletionsDTO imageCompletionsDTO, String prompt, AiModelEntity aiModelEntity);

	/**
     * 提交 ARK 视频生成任务。
     *
     * @param aiModelEntity 当前选中的 ARK 视频模型配置
     * @param videoCompletionsDTO 视频生成业务参数，支持文生视频和图生视频
     * @return 统一的视频任务提交结果
	 */
    AiVideoTaskDTO.VideoRequestModelResponse generateVideo(AiModelEntity aiModelEntity,
                                                                     AiVideoCompletionsDTO videoCompletionsDTO);

    /**
     * 查询 ARK 视频任务状态。
     *
     * @param aiModelEntity 当前选中的 ARK 视频模型配置
     * @param taskId        视频任务 ID
     * @return 统一的视频任务状态结果
     */
    AiVideoTaskDTO.VideoGetModelResponse getVideo(AiModelEntity aiModelEntity, String taskId);

    /**
     * 对文本内容执行 ARK 多模态嵌入。
     *
     * @param aiModelEntity 当前选中的 ARK 嵌入模型配置
     * @param text          待向量化的文本内容
     * @return 文本对应的向量结果
     */
    List<Float> embedText(AiModelEntity aiModelEntity, String text);

    /**
     * 对图片内容执行 ARK 多模态嵌入。
     *
     * @param aiModelEntity  当前选中的 ARK 嵌入模型配置
     * @param imageUrlOrData 图片 URL、Data URL 或 Base64 数据
     * @return 图片对应的向量结果
     */
    List<Float> embedImage(AiModelEntity aiModelEntity, String imageUrlOrData);

}
