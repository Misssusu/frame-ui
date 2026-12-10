package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;

/**
 * AI 投标项目状态与版本快照。
 *
 * @param status 项目状态
 * @param sourceVersion 招标文件版本
 * @param requirementsVersion 招标要求版本
 * @param outlineVersion 标书大纲版本
 * @param documentVersion 标书正文版本
 * @param projectVersion 项目聚合版本
 */
public record AiTenderProjectVersions(AiTenderProjectStatusEnum status, int sourceVersion, int requirementsVersion,
		int outlineVersion, int documentVersion, int projectVersion) {
}
