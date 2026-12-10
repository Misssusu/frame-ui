package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * AI 投标项目版本失效策略。
 */
@Component
public class AiTenderVersionPolicy {

	/**
	 * 创建项目版本快照。
	 * @param project 项目
	 * @return 版本快照
	 */
	public AiTenderProjectVersions snapshot(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		return new AiTenderProjectVersions(project.getStatus(), value(project.getSourceVersion()),
				value(project.getRequirementsVersion()), value(project.getOutlineVersion()),
				value(project.getDocumentVersion()), value(project.getProjectVersion()));
	}

	/**
	 * 判断项目是否仍与预期版本一致。
	 * @param project 当前项目
	 * @param expected 预期版本
	 * @return 是否一致
	 */
	public boolean matches(AiTenderProjectEntity project, AiTenderProjectVersions expected) {
		return project != null && expected != null && snapshot(project).equals(expected);
	}

	/**
	 * 判断预期版本是否仍与项目一致。
	 * @param expected 预期版本
	 * @param project 当前项目
	 * @return 是否一致
	 */
	public boolean matches(AiTenderProjectVersions expected, AiTenderProjectEntity project) {
		return matches(project, expected);
	}

	/**
	 * 解读结果变更后失效所有下游版本。
	 * @param project 项目
	 * @return 已更新版本的项目
	 */
	public AiTenderProjectEntity invalidateFromInterpretation(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		project.setRequirementsVersion(next(project.getRequirementsVersion()));
		project.setOutlineVersion(next(project.getOutlineVersion()));
		project.setDocumentVersion(next(project.getDocumentVersion()));
		project.setProjectVersion(next(project.getProjectVersion()));
		return project;
	}

	/**
	 * 招标要求变更后失效大纲与正文版本。
	 * @param project 项目
	 * @return 已更新版本的项目
	 */
	public AiTenderProjectEntity invalidateFromRequirements(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		project.setRequirementsVersion(next(project.getRequirementsVersion()));
		project.setOutlineVersion(next(project.getOutlineVersion()));
		project.setDocumentVersion(next(project.getDocumentVersion()));
		project.setProjectVersion(next(project.getProjectVersion()));
		return project;
	}

	/**
	 * 大纲变更后失效正文版本。
	 * @param project 项目
	 * @return 已更新版本的项目
	 */
	public AiTenderProjectEntity invalidateFromOutline(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		project.setOutlineVersion(next(project.getOutlineVersion()));
		project.setDocumentVersion(next(project.getDocumentVersion()));
		project.setProjectVersion(next(project.getProjectVersion()));
		return project;
	}

	/**
	 * 正文变更后递增文档与项目版本。
	 * @param project 项目
	 * @return 已更新版本的项目
	 */
	public AiTenderProjectEntity invalidateFromDocument(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		project.setDocumentVersion(next(project.getDocumentVersion()));
		project.setProjectVersion(next(project.getProjectVersion()));
		return project;
	}

	/**
	 * 仅递增项目聚合版本。
	 * @param project 项目
	 * @return 已更新版本的项目
	 */
	public AiTenderProjectEntity invalidateFromProject(AiTenderProjectEntity project) {
		Objects.requireNonNull(project, "project");
		project.setProjectVersion(next(project.getProjectVersion()));
		return project;
	}

	private int value(Integer version) {
		return version == null ? 0 : version;
	}

	private int next(Integer version) {
		return Math.incrementExact(value(version));
	}

}
