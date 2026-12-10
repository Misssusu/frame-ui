package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * PaddleOCR 异步 Job API 响应数据传输对象
 * <p>
 * 适配新版 PaddleOCR 云端异步 API（/api/v2/ocr/jobs），
 * 用于提交 Job 和查询 Job 状态的响应封装。
 *
 * @author frame
 * @date 2026/02/11
 */
@Data
public class PPOcrJobResponseDTO {

	/**
     * 请求 ID
     */
    private String traceId;

    /**
     * 接口状态码，成功为 0
     */
    private Integer code;

    /**
     * 接口响应信息
     */
    private String msg;

    /**
	 * 响应数据
	 */
	private JobData data;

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
	 * Job 数据
	 */
	@Data
	public static class JobData {

		/**
		 * Job 唯一标识
		 */
		private String jobId;

		/**
		 * Job 状态：pending、running、done、failed
		 */
		private String state;

		/**
		 * 错误信息（state=failed 时有效）
		 */
		private String errorMsg;

		/**
		 * 解析进度
		 */
		private ExtractProgress extractProgress;

		/**
		 * 结果 URL（state=done 时有效）
		 */
		private ResultUrl resultUrl;

	}

	/**
	 * 解析进度
	 */
	@Data
	public static class ExtractProgress {

		/**
		 * 文档总页数
		 */
		private Integer totalPages;

		/**
		 * 已解析页数
		 */
		private Integer extractedPages;

		/**
		 * 开始时间
		 */
		private String startTime;

		/**
		 * 结束时间
		 */
		private String endTime;

	}

	/**
	 * 结果 URL
	 */
	@Data
	public static class ResultUrl {

		/**
		 * JSONL 格式结果文件 URL
		 */
		private String jsonUrl;

	}

}
