package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import lombok.Builder;
import lombok.Data;

/**
 * 大纲生成服务创建项目草稿命令。
 */
@Data
@Builder
public class AipptOutlineDraftCommand {

	private String title;

	private String topic;

	private String supplement;

	private String requirementFileName;

	private String requirementFileUrl;

	private String requirementFileContent;

	private AipptOutlineVO outline;

	private String language;

	private AipptContentStyleEnum contentStyle;

	private Integer contentPageCount;

	private String modelName;

	private Long templateId;

	private Integer templateVersion;

}
