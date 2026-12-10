package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

/**
 * PaddleOCR VL 1.5 版面解析服务配置
 * <p>
 * 集成百度飞桨 PaddleOCR VL 1.5 服务，提供高精度的文档版面分析和OCR识别能力， 支持PDF和图片格式，可输出Markdown格式的结构化内容。
 *
 * @author frame
 * @date 2025/12/26
 */
@Data
public class PPOcrProperties {

	/**
     * 是否启用 PaddleOCR VL 1.5 服务
	 */
	private boolean enabled = false;

	/**
	 * 是否启用文档方向分类
	 */
	private boolean useDocOrientationClassify = false;

	/**
	 * 是否启用文档去扭曲
	 */
	private boolean useDocUnwarping = false;

	/**
	 * 是否启用图表识别
	 */
	private boolean useChartRecognition = false;

	/**
	 * 读取超时时间（秒）
	 */
	private int readTimeout = 300;

}
