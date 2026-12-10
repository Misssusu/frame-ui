package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;

/**
 * 幻灯片生成期间使用的不可变项目快照，不持有数据库事务或锁。
 */
public record AipptSlidesGenerationContext(Long projectId, String modelName, String language,
		AipptContentStyleEnum contentStyle, Integer contentPageCount, Long templateId, Integer templateVersion,
		AipptOutlineVO outline, String outlineMarkdown, String outlineContent, String supplement,
		String requirementFileContent) {
}
