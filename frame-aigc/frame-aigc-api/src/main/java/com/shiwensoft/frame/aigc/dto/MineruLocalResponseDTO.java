package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * Mineru本地响应DTO
 *
 * @author frame
 * @date 2025/10/19
 */
@Data
public class MineruLocalResponseDTO {

	private String status;

	private ResultDTO result;

	private String error;

	@Data
	public static class ResultDTO {

		private String fileName;

		private String md;

	}

}
