package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

/**
 * AI 图像生成节点参数配置
 * <p>
 * 用于在工作流中执行图像生成操作，支持文生图和图生图
 * prompt 和 image 从节点的 inputParams 中获取
 *
 * @author frame
 * @date 2025/12/26
 */
@Data
public class AiImageGenNode {

	/**
	 * 图像生成模型名称
	 */
	private String model;

	/**
	 * 正向提示词
	 * 描述想要生成的图像内容
	 */
	private String prompt;

	/**
	 * 负向提示词
	 * 描述不希望在图像中出现的内容
	 */
	private String negativePrompt;

	/**
	 * 图像尺寸
	 * 生成图像的分辨率，如：512x512、1024x1024等
	 */
	private String imageSize;

}
