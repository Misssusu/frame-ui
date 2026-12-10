package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.feign.RemoteRoleService;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO.VisibleUser;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentRoleMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 文档可见主体服务实现，保留历史角色接口。
 *
 * @author frame
 * @date 2026-08-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDocumentRoleServiceImpl extends ServiceImpl<AiDocumentRoleMapper, AiDocumentRoleEntity>
		implements AiDocumentRoleService {

	private final RemoteRoleService remoteRoleService;

	/**
	 * 查询文档当前限定的角色ID，并按角色ID升序返回。
	 * @param documentId 文档ID
	 * @return 文档限定的角色ID列表；未限定角色时返回空列表
	 */
	@Override
	public List<Long> listRoleIds(Long documentId) {
		return baseMapper
			.selectList(Wrappers.<AiDocumentRoleEntity>lambdaQuery()
				.eq(AiDocumentRoleEntity::getDocumentId, documentId)
				.eq(AiDocumentRoleEntity::getSubjectType, "role")
				.orderByAsc(AiDocumentRoleEntity::getRoleId))
			.stream()
			.map(AiDocumentRoleEntity::getRoleId)
			.toList();
	}

	/**
	 * 在同一事务内删除文档原有角色关系，再批量保存去空、去重后的最新角色关系。
	 * @param documentId 文档ID，不能为空
	 * @param roleIds 最新角色ID集合，不能为空；空集合表示解除角色限制
	 * @throws NullPointerException 当文档ID或角色ID集合为 {@code null} 时抛出
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public void replaceRoleIds(Long documentId, Collection<Long> roleIds) {
		Objects.requireNonNull(documentId, "documentId");
		Objects.requireNonNull(roleIds, "roleIds");
		baseMapper.delete(Wrappers.<AiDocumentRoleEntity>lambdaQuery()
			.eq(AiDocumentRoleEntity::getDocumentId, documentId)
			.eq(AiDocumentRoleEntity::getSubjectType, "role"));

		Set<Long> distinctRoleIds = new LinkedHashSet<>();
		for (Long roleId : roleIds) {
			if (roleId != null) {
				distinctRoleIds.add(roleId);
			}
		}

		List<AiDocumentRoleEntity> relations = distinctRoleIds.stream().map(roleId -> {
			AiDocumentRoleEntity relation = new AiDocumentRoleEntity();
			relation.setDocumentId(documentId);
			relation.setRoleId(roleId);
			return relation;
		}).toList();
		if (CollUtil.isNotEmpty(relations)) {
			saveBatch(relations);
		}
	}

	/**
	 * 删除指定文档的全部可见主体关系。
	 * @param documentIds 文档ID集合；为空时不执行删除
	 */
	@Override
	public void removeByDocumentIds(Collection<Long> documentIds) {
		if (CollUtil.isEmpty(documentIds)) {
			return;
		}
		baseMapper
			.delete(Wrappers.<AiDocumentRoleEntity>lambdaQuery().in(AiDocumentRoleEntity::getDocumentId, documentIds));
	}

	/**
	 * 查询文档的全部可见主体；名称无法解析时保留原始 ID。
	 * @param documentId 文档 ID
	 * @return 配置列表；未配置时为空列表
	 */
	@Override
	public List<VisibleUser> listVisibleUsers(Long documentId) {
		var rows = baseMapper.selectList(
				Wrappers.<AiDocumentRoleEntity>lambdaQuery().eq(AiDocumentRoleEntity::getDocumentId, documentId));
		Map<Long, String> roleNames = new HashMap<>();
		if (rows.stream().anyMatch(row -> "role".equals(row.getSubjectType()))) {
			var response = remoteRoleService.getAllRole();
			if (Objects.nonNull(response) && response.isOk() && Objects.nonNull(response.getData())) {
				response.getData().forEach(role -> roleNames.put(role.getRoleId(), role.getRoleName()));
			}
		}
		return rows.stream().map(row -> {
			VisibleUser item = new VisibleUser();
			item.setId(row.getRoleId());
			item.setType(row.getSubjectType());
			String name = "role".equals(row.getSubjectType()) ? roleNames.get(row.getRoleId()) : row.getSubjectName();
			item.setName(StrUtil.blankToDefault(name, StrUtil.blankToDefault(row.getSubjectName(),
					row.getSubjectType() + StrUtil.SPACE + row.getRoleId())));
			return item;
		}).toList();
	}

	/**
	 * 按类型和 ID 去重后完整替换文档范围；校验失败时不删除原关系。
	 * @param documentId 文档 ID，不可为 null
	 * @param items 主体列表，不可为 null；空列表解除全部限制
	 * @throws NullPointerException 文档 ID、列表或列表元素为 null 时抛出
	 * @throws IllegalArgumentException 主体类型、ID 或名称不合法时抛出
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public void replaceVisibleUsers(Long documentId, List<VisibleUser> items) {
		Objects.requireNonNull(documentId, "documentId");
		items.forEach(VisibleUser::validate);
		Map<String, AiDocumentRoleEntity> distinct = new LinkedHashMap<>();
		for (var item : items) {
			var row = new AiDocumentRoleEntity();
			row.setDocumentId(documentId);
			row.setRoleId(item.getId());
			row.setSubjectType(item.getType());
			row.setSubjectName(item.getName());
			distinct.put(item.getType() + StrUtil.COLON + item.getId(), row);
		}
		removeByDocumentIds(List.of(documentId));
		if (MapUtil.isNotEmpty(distinct))
			saveBatch(distinct.values());
	}

	/** {@inheritDoc} */
	@Override
	public DocumentVisibilityScope resolveDocumentVisibility(Long datasetId, Collection<Long> roleIds) {
		return resolveForSubject(datasetId, new VisibilitySubject(null, List.of(), List.of(),
				Objects.isNull(roleIds) ? List.of() : new ArrayList<>(roleIds)));
	}

	/**
	 * 按身份计算文档检索范围；任一主体匹配即可访问，查询或计算异常时拒绝全部文档。
	 * @param datasetId 知识库 ID
	 * @param subject 服务端身份快照；null 无法匹配受限文档
	 * @return 不可变范围；无文档或无匹配结果时拒绝全部文档
	 */
	@Override
	public DocumentVisibilityScope resolveForSubject(Long datasetId, VisibilitySubject subject) {
		try {
			List<AiDocumentRoleEntity> rows = baseMapper.selectDocumentRoleRows(datasetId);
			if (CollUtil.isEmpty(rows))
				return DocumentVisibilityScope.denyAll();
			Map<Long, Boolean> accessible = new LinkedHashMap<>();
			boolean restricted = false;
			for (var row : rows) {
				restricted |= Objects.nonNull(row.getRoleId());
				boolean matches = Objects.isNull(row.getRoleId())
						|| subject.matches(row.getSubjectType(), row.getRoleId());
				accessible.merge(row.getDocumentId(), matches, Boolean::logicalOr);
			}
			if (!restricted)
				return DocumentVisibilityScope.unrestricted();
			List<Long> ids = accessible.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList();
			return CollUtil.isEmpty(ids) ? DocumentVisibilityScope.denyAll()
					: DocumentVisibilityScope.restrictedIds(ids);
		}
		catch (Exception ex) {
			log.warn("计算知识库 {} 的文档可见范围失败，拒绝文档访问", datasetId, ex);
			return DocumentVisibilityScope.denyAll();
		}
	}

}
