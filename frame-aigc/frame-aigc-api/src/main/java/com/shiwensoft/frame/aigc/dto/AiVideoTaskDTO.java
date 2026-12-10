package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

import java.util.List;

/**
 * AI 视频任务响应 DTO。
 * <p>
 * 用于统一承载视频任务提交结果和任务状态查询结果。
 *
 * @author frame
 * @date 2026/06/18
 */
public class AiVideoTaskDTO {

	/**
	 * 视频请求模型响应类，用于封装视频生成请求的初始响应数据。
	 */
	@Data
	public static class VideoRequestModelResponse {

		/**
		 * 请求ID，用于查询视频生成状态的唯一标识符。
		 */
		private String requestId;

	}

	/**
	 * 视频查询模型响应类，用于封装查询视频生成状态的响应数据。
	 */
	@Data
	public static class VideoGetModelResponse {

		/**
		 * 生成状态，表示视频生成的当前状态。
		 */
		private String status;

		/**
		 * 失败原因，当状态为 failed 时说明失败的具体原因。
		 */
		private String reason;

		/**
		 * 视频生成结果，包含生成的视频信息。
		 */
		private VideoGetModelResult results;

	}

	/**
	 * 视频生成结果内部类，封装生成的视频列表。
	 */
	@Data
	public static class VideoGetModelResult {

		/**
		 * 视频列表，包含所有生成的视频信息。
		 */
		private List<Video> videos;

	}

	/**
	 * 视频内部类，封装单个视频的信息。
	 */
	@Data
	public static class Video {

		/**
		 * 视频 URL。
		 */
		private String url;

		/**
		 * 视频缩略图 URL。
		 */
		private String thumbnailUrl;

	}

}
