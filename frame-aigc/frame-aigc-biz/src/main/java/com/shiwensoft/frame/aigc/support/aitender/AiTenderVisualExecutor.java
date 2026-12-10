package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderVisualStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiTenderProjectMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderSectionMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderVisualMapper;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 标书信息图异步执行器。同一项目在单个应用实例中始终串行执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiTenderVisualExecutor {

	private static final Set<String> ACTIVE_PROJECTS = ConcurrentHashMap.newKeySet();

	private final AiTenderVisualMapper visualMapper;

	private final AiTenderProjectMapper projectMapper;

	private final AiTenderSectionMapper sectionMapper;

	private final AiTenderModelGenerationService modelGenerationService;

	@Async
	public void execute(Long projectId, Long tenantId) {
		String key = tenantId + ":" + projectId;
		if (!ACTIVE_PROJECTS.add(key)) {
			return;
		}
		try {
			TenantBroker.runAs(tenantId, ignored -> drain(projectId, tenantId));
		}
		finally {
			ACTIVE_PROJECTS.remove(key);
			boolean pending = TenantBroker.applyAs(tenantId,
					ignored -> visualMapper.selectNextGenerating(projectId, tenantId) != null);
			if (pending) {
				execute(projectId, tenantId);
			}
		}
	}

	private void drain(Long projectId, Long tenantId) {
		AiTenderVisualEntity visual;
		while ((visual = visualMapper.selectNextGenerating(projectId, tenantId)) != null) {
			generate(visual, tenantId);
		}
	}

	private void generate(AiTenderVisualEntity visual, Long tenantId) {
		try {
			AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(visual.getProjectId(),
					tenantId);
			AiTenderSectionEntity section = sectionMapper.selectByIdInProject(visual.getSectionId(),
					visual.getProjectId(), tenantId);
			if (project == null || section == null || !java.util.Objects.equals(section.getContentVersion(),
					visual.getSectionContentVersion()) || StrUtil.isBlank(section.getContentMd())) {
				discard(visual);
				return;
			}
			AiTenderModelGenerationService.InfographicResult result = modelGenerationService
				.infographic(project.getModelName(), section);
			if (!result.eligible()) {
				discard(visual);
				return;
			}
			visual.setTitle(StrUtil.subWithLength(result.title(), 0, 200));
			visual.setReason(StrUtil.subWithLength(result.reason(), 0, 500));
			visual.setAnchorText(StrUtil.subWithLength(result.anchorText(), 0, 500));
			visual.setSyntax(result.syntax());
			visual.setStatus(AiTenderVisualStatusEnum.WAIT_RENDER);
			visual.setErrorMessage(null);
			if (visualMapper.updateById(visual) != 1) {
				throw new IllegalStateException("信息图语法保存失败");
			}
		}
		catch (Exception exception) {
			log.warn("AI 标书信息图{}生成失败", visual.getId(), exception);
			visualMapper.updateStatus(visual.getId(), visual.getProjectId(), tenantId,
					AiTenderVisualStatusEnum.FAILED,
					StrUtil.subWithLength(StrUtil.blankToDefault(exception.getMessage(), "生成失败"), 0, 500),
					visual.getCreateBy());
		}
	}

	private void discard(AiTenderVisualEntity visual) {
		visualMapper.logicalDiscardById(visual.getId(), visual.getProjectId(), visual.getTenantId());
	}

}
