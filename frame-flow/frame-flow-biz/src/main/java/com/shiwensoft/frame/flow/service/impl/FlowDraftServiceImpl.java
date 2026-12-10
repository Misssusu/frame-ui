package com.shiwensoft.frame.flow.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.flow.dto.FlowDraftDTO;
import com.shiwensoft.frame.flow.entity.FlowDraft;
import com.shiwensoft.frame.flow.mapper.FlowDraftMapper;
import com.shiwensoft.frame.flow.service.IFlowDraftService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Objects;

/** 个人流程草稿存储；字段约束由 {@link FlowDraftDTO} 注解校验，这里只校验注解无法表达的内容大小与结构。 */
@Service
public class FlowDraftServiceImpl extends ServiceImpl<FlowDraftMapper, FlowDraft> implements IFlowDraftService {

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public FlowDraft saveDraft(long tenant, long user, FlowDraftDTO draft) {
		if (draft.getPayload().getBytes(StandardCharsets.UTF_8).length > 1000000
				|| !JSONUtil.isTypeJSONObject(draft.getPayload())) {
			throw new IllegalArgumentException("草稿内容必须是 JSON 对象，最多 1 MB");
		}
		JSONUtil.parseObj(draft.getPayload());
		FlowDraft entity = new FlowDraft();
		entity.setFlowId(draft.getFlowId());
		entity.setTitle(draft.getTitle());
		entity.setPayload(draft.getPayload());
		entity.setUpdatedAt(LocalDateTime.now());
		if (StrUtil.isBlank(draft.getId())) {
			entity.setTenantId(tenant);
			entity.setUserId(user);
			entity.setKind(draft.getKind());
			entity.setRevision(1L);
			save(entity);
			return getDraft(tenant, user, entity.getId());
		}
		// 乐观锁插件追加 revision 条件并递增版本号。
		entity.setRevision(draft.getRevision());
		if (!update(entity,
				Wrappers.<FlowDraft>lambdaUpdate()
					.eq(FlowDraft::getId, draft.getId())
					.eq(FlowDraft::getTenantId, tenant)
					.eq(FlowDraft::getUserId, user)
					.eq(FlowDraft::getKind, draft.getKind()))) {
			throw new IllegalStateException("草稿已被修改或删除，请重新打开后再保存");
		}
		return getDraft(tenant, user, draft.getId());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public FlowDraft getDraft(long tenant, long user, String id) {
		FlowDraft draft = lambdaQuery().eq(FlowDraft::getId, id)
			.eq(FlowDraft::getTenantId, tenant)
			.eq(FlowDraft::getUserId, user)
			.one();
		if (Objects.isNull(draft)) {
			throw new IllegalStateException("草稿不存在或无权访问");
		}
		return draft;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public IPage<FlowDraft> pageDraft(Page<FlowDraft> page, long tenant, long user, String kind, String flowId) {
		return lambdaQuery()
			.select(FlowDraft::getId, FlowDraft::getKind, FlowDraft::getFlowId, FlowDraft::getTitle,
					FlowDraft::getRevision, FlowDraft::getUpdatedAt)
			.eq(FlowDraft::getTenantId, tenant)
			.eq(FlowDraft::getUserId, user)
			.eq(FlowDraft::getKind, kind)
			.eq(Objects.nonNull(flowId), FlowDraft::getFlowId, flowId)
			.orderByDesc(FlowDraft::getUpdatedAt)
			.orderByDesc(FlowDraft::getId)
			.page(page);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public boolean removeDraft(long tenant, long user, String id, long revision) {
		return remove(Wrappers.<FlowDraft>lambdaQuery()
			.eq(FlowDraft::getId, id)
			.eq(FlowDraft::getTenantId, tenant)
			.eq(FlowDraft::getUserId, user)
			.eq(FlowDraft::getRevision, revision));
	}

}
