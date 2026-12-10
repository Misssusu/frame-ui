package com.shiwensoft.frame.aigc.support.handler.rag;

import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 根据当前安全上下文解析 RAG 请求使用的文档可见范围。
 * <p>
 * 先校验知识库访问范围，再按服务端身份快照计算文档检索范围；匿名调用不具备组织身份。
 * </p>
 *
 * @author frame
 * @date 2026-08-10
 */
@Component
@RequiredArgsConstructor
public class RagDocumentVisibilityResolver {

	private final AiDocumentRoleService aiDocumentRoleService;

	private final AiDatasetService datasetService;

	private final VisibilitySubjectResolver subjectResolver;

	/**
	 * 使用服务端身份快照，先校验知识库，再计算文档检索范围。
	 * @param datasetId 知识库 ID
	 * @param subject 可信身份快照，不可为 null
	 * @return 文档可见范围
	 * @throws AccessDeniedException 知识库不存在或不允许当前身份访问时抛出
	 */
	public DocumentVisibilityScope resolveForSubject(Long datasetId, VisibilitySubject subject) {
		if (!datasetService.canAccess(datasetId, subject))
			throw new AccessDeniedException("无权访问此知识库");
		return aiDocumentRoleService.resolveForSubject(datasetId, subject);
	}

	/**
	 * 按当前安全上下文解析文档可见范围。
	 * @param datasetId 知识库 ID
	 * @return 本次请求不可变的文档可见范围
	 */
	public DocumentVisibilityScope resolve(Long datasetId) {
		return resolveForSubject(datasetId, subjectResolver.current());
	}

	/**
	 * 兼容历史内部调用的角色快照。没有用户身份时，仅允许对外开放的知识库。
	 * @param datasetId 知识库 ID
	 * @param roleIds 调用开始时获取的角色ID快照；为空时按无角色处理
	 * @return 本次调用不可变的文档可见范围
	 */
	public DocumentVisibilityScope resolve(Long datasetId, Collection<Long> roleIds) {
		List<Long> roleSnapshot = roleIds == null ? List.of()
				: roleIds.stream().filter(Objects::nonNull).distinct().toList();
		return resolveForSubject(datasetId, new VisibilitySubject(null, List.of(), List.of(), roleSnapshot));
	}

}
