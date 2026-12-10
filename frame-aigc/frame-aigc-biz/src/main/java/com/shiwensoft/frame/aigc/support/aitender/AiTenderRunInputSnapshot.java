package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;

import java.util.List;

/**
 * AI 投标运行输入版本快照。
 *
 * @param projectId 项目 ID
 * @param runType 运行类型
 * @param sectionId 章节 ID
 * @param versions 项目版本
 * @param sourceHash 源文件哈希
 * @param sectionContentVersion 单章节内容版本
 * @param roleIds 运行发起时的角色ID快照
 * @param visibilitySubject 运行发起时的完整身份快照；历史记录为 null
 */
public record AiTenderRunInputSnapshot(Long projectId, AiTenderRunTypeEnum runType, Long sectionId,
		AiTenderProjectVersions versions, String sourceHash, Integer sectionContentVersion, List<Long> roleIds,
		VisibilitySubject visibilitySubject) {

	/**
	 * 创建兼容旧调用方的运行快照，完整身份置为 null。
	 * @param projectId 项目 ID
	 * @param runType 运行类型
	 * @param sectionId 章节 ID，可为 null
	 * @param versions 项目版本快照
	 * @param sourceHash 源文件哈希
	 * @param sectionContentVersion 章节内容版本，可为 null
	 * @param roleIds 角色快照；null 按空列表处理
	 */
	public AiTenderRunInputSnapshot(Long projectId, AiTenderRunTypeEnum runType, Long sectionId,
			AiTenderProjectVersions versions, String sourceHash, Integer sectionContentVersion, List<Long> roleIds) {
		this(projectId, runType, sectionId, versions, sourceHash, sectionContentVersion, roleIds, null);
	}

	public AiTenderRunInputSnapshot {
		roleIds = roleIds == null ? List.of() : List.copyOf(roleIds);
	}

}
