package com.shiwensoft.frame.aigc.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** AI 演示文稿需求文件解析结果。 */
@Data
@AllArgsConstructor
public class AipptRequirementFileVO {

	private String fileName;

	private String fileUrl;

	private String content;

	private Integer characterCount;

}
