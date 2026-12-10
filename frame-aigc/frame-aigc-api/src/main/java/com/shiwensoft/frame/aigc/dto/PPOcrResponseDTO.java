package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * PaddleOCR VL 1.5 版面解析响应数据传输对象
 *
 * @author frame
 * @date 2025/12/26
 */
@Data
public class PPOcrResponseDTO {

    /**
     * 接口状态码，成功为 0
     */
    private Integer code;

    /**
     * 接口响应信息
     */
    private String msg;

	/**
	 * 解析结果
	 */
	private Result result;

	/**
	 * 错误码
	 */
	@JsonProperty("error_code")
	private Integer errorCode;

	/**
	 * 错误信息
	 */
	@JsonProperty("error_msg")
	private String errorMsg;

	/**
	 * 判断响应是否成功
	 */
	public boolean isSuccess() {
        return (code == null || code == 0) && errorCode == null && result != null
                && result.getLayoutParsingResults() != null;
	}

	/**
	 * 获取所有页面的Markdown文本
	 */
	public String getAllMarkdownText() {
		if (result == null || result.getLayoutParsingResults() == null) {
			return "";
		}

		StringBuilder sb = new StringBuilder();
		for (LayoutParsingResult pageResult : result.getLayoutParsingResults()) {
            if (pageResult.getMarkdown() != null && pageResult.getMarkdown().getText() != null
                    && !pageResult.getMarkdown().getText().isBlank()) {
                sb.append(pageResult.getMarkdown().getText().strip());
				sb.append("\n\n");
			}
		}
		return sb.toString().trim();
	}

	/**
	 * 解析结果
	 */
	@Data
	public static class Result {

		/**
		 * 版面解析结果列表
		 */
		@JsonProperty("layoutParsingResults")
		private List<LayoutParsingResult> layoutParsingResults;

	}

	/**
	 * 单页版面解析结果
	 */
	@Data
	public static class LayoutParsingResult {

		/**
		 * Markdown格式的解析结果
		 */
		private MarkdownResult markdown;

        /**
         * 输出图片映射
         */
        private Map<String, String> outputImages;

	}

	/**
	 * Markdown解析结果
	 */
	@Data
	public static class MarkdownResult {

		/**
		 * Markdown格式的文本内容
		 */
		private String text;

		/**
		 * 图片映射
		 */
		private Map<String, String> images;

	}

}
