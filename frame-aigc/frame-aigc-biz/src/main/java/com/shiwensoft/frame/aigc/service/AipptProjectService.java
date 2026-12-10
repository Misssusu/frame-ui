package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AipptDraftSaveDTO;
import com.shiwensoft.frame.aigc.dto.AipptOutlineTextApplyDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualReviewDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineDraftCommand;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesGenerationContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptVisualRegenerationContext;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualRegenerationDoneVO;

import java.util.List;

/**
 * AI 演示文稿项目服务。
 */
public interface AipptProjectService {

	IPage<AipptProjectVO> page(Page<AipptProjectEntity> page, String title, AipptProjectStatusEnum status);

	AipptProjectVO get(Long id);

	AipptProjectVO copy(Long id);

	void remove(Long id);

	AipptProjectVO createOutlineDraft(AipptOutlineDraftCommand command);

	AipptProjectVO saveOutlineDraft(Long projectId, AipptOutlineDraftCommand command);

	AipptProjectVO savePlanningDraft(Long projectId, AipptDraftSaveDTO dto);

	AipptProjectVO applyOutlineText(Long projectId, AipptOutlineTextApplyDTO dto);

	AipptSlidesGenerationContext validateSlidesGeneration(Long projectId, String modelName,
			Long templateId, Integer templateVersion, AipptOutlineVO outline);

	AipptProjectVO commitSlidesGeneration(AipptSlidesGenerationContext context, List<AipptSlideVO> slides);

	AipptProjectVO reviewVisual(Long projectId, AipptVisualReviewDTO dto);

	AipptVisualRegenerationContext validateVisualRegeneration(Long projectId, AipptVisualRegenerateDTO dto);

	AipptVisualRegenerationDoneVO commitVisualRegeneration(AipptVisualRegenerationContext context, AipptSlideVO generated);

}
