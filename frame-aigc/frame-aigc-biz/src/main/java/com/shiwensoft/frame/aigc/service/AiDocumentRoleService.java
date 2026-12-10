package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO.VisibleUser;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;

import java.util.Collection;
import java.util.List;

/**
 * 文档可见主体服务接口，保留历史角色接口。
 *
 * @author frame
 * @date 2026-08-10
 */
public interface AiDocumentRoleService extends IService<AiDocumentRoleEntity> {

	/**
	 * 查询文档已配置的可见角色。
	 * @param documentId 文档ID
	 * @return 角色ID列表
	 */
	List<Long> listRoleIds(Long documentId);

	/**
	 * 查询文档的全部可见主体；名称无法解析时保留原始 ID。
	 * @param documentId 文档 ID
	 * @return 配置列表；未配置时为空列表
	 */
	List<VisibleUser> listVisibleUsers(Long documentId);

	/**
	 * 按类型和 ID 去重后完整替换文档范围；校验失败时不删除原关系。
	 * @param documentId 文档 ID，不可为 null
	 * @param items 主体列表，不可为 null；空列表解除全部限制
	 * @throws NullPointerException 文档 ID、列表或列表元素为 null 时抛出
	 * @throws IllegalArgumentException 主体类型、ID 或名称不合法时抛出
	 */
	void replaceVisibleUsers(Long documentId, List<VisibleUser> items);

	/**
	 * 按身份计算文档检索范围；任一主体匹配即可访问，查询或计算异常时拒绝全部文档。
	 * @param datasetId 知识库 ID
	 * @param subject 服务端身份快照；null 无法匹配受限文档
	 * @return 不可变范围；无文档或无匹配结果时拒绝全部文档
	 */
	DocumentVisibilityScope resolveForSubject(Long datasetId, VisibilitySubject subject);

	/**
	 * 替换文档的可见角色，保留部门、岗位和人员配置。
	 * <p>
	 * 输入中的空角色ID会被忽略，重复角色ID只保存一次。
	 * @param documentId 文档ID
	 * @param roleIds 角色ID集合，空集合表示解除限制
	 * @throws NullPointerException 当文档ID或角色ID集合为 {@code null} 时抛出
	 */
	void replaceRoleIds(Long documentId, Collection<Long> roleIds);

	/**
	 * 删除文档的全部角色关系。
	 * @param documentIds 文档ID集合
	 */
	void removeByDocumentIds(Collection<Long> documentIds);

	/**
	 * 根据本次请求的角色快照计算知识库内的文档可见范围。
	 * <p>
	 * 数据查询异常或正常计算出的可见范围为空时，均返回 {@link DocumentVisibilityScope.Mode#DENY_ALL}。
	 * @param datasetId 知识库ID
	 * @param roleIds 本次请求开始时获取的最新角色ID快照
	 * @return 文档可见范围
	 */
	DocumentVisibilityScope resolveDocumentVisibility(Long datasetId, Collection<Long> roleIds);

}
