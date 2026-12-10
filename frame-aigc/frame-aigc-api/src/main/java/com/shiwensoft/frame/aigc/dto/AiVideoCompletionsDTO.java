package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * AI视频生成完成数据传输对象
 * <p>
 * 用于传输AI视频生成所需的参数和配置信息，支持文生视频、图生视频等功能
 *
 * @author frame
 * @date 2025/05/07
 */
@Data
@JsonInclude(JsonInclude.Include.NON_EMPTY) // 仅当字段非 null 且非 "" 时才序列化
public class AiVideoCompletionsDTO {

	/**
	 * 正向提示词
	 * <p>
	 * 描述想要生成的视频内容的详细文本提示
	 */
	@JsonProperty("prompt")
	@JsonAlias("prompt")
	private String prompt;

	/**
	 * 负向提示词
	 * <p>
	 * 描述不希望在视频中出现的内容，用于优化生成效果
	 */
	@JsonProperty("negative_prompt")
	@JsonAlias("negativePrompt")
	private String negativePrompt;

	/**
	 * 视频画面尺寸
	 * <p>
	 * 指定生成视频的分辨率，如："1280x720"、"1920x1080"等
	 */
	@JsonProperty("image_size")
	@JsonAlias("imageSize")
	private String imageSize;

    /**
     * 视频清晰度档位
     * <p>
     * 用于支持按模型能力传递 720P / 1080P 等档位，不再由后端推断。
     */
    @JsonProperty("resolution")
    @JsonAlias("resolution")
    private String resolution;

    /**
     * 视频比例
     * <p>
     * 用于支持 16:9 / 9:16 / 1:1 等比例，不再由后端推断。
     */
    @JsonProperty("ratio")
    @JsonAlias("ratio")
    private String ratio;

	/**
	 * 随机种子值
	 * <p>
	 * 用于控制生成结果的随机性，相同种子值可复现相同结果
	 */
	@JsonProperty("seed")
	@JsonAlias("seed")
	private Integer seed;

	/**
	 * 参考图片
	 * <p>
	 * 图生视频模式下的输入图片URL或Base64编码
	 */
    @JsonProperty("image")
    @JsonAlias({"image", "firstFrame"})
    private String image;

    /**
     * 尾帧图片
     * <p>
     * 首尾帧生视频模式下的尾帧图片，可为 URL 或 Data URL
     */
    @JsonProperty("last_frame")
    @JsonAlias("lastFrame")
    private String lastFrame;

    /**
     * 驱动音频
     * <p>
     * 图生视频时的驱动音频，可为 URL 或 Data URL
     */
    @JsonProperty("audio")
    @JsonAlias({"audio", "drivingAudio"})
    private String audio;

    /**
     * 视频时长
     * <p>
     * 单位为秒
     */
    @JsonProperty("duration")
    @JsonAlias("duration")
    private Integer duration;

    /**
     * 是否添加水印
     */
    @JsonProperty("watermark")
    @JsonAlias("watermark")
    private Boolean watermark;

	/**
	 * AI模型标识
	 * <p>
	 * 指定用于生成视频的AI模型，如："stable-video-diffusion"等
	 */
	@JsonProperty("model")
	@JsonAlias("model")
	private String model;

}
