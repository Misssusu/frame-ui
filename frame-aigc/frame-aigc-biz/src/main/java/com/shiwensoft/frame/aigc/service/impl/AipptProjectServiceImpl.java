package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.dto.AipptDraftSaveDTO;
import com.shiwensoft.frame.aigc.dto.AipptOutlineTextApplyDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualReviewDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.entity.AipptTemplateEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.mapper.AipptProjectMapper;
import com.shiwensoft.frame.aigc.mapper.AipptTemplateMapper;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.support.aippt.AipptAccessContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineDraftCommand;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptResourceValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesGenerationContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptVisualRegenerationContext;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualRegenerationDoneVO;
import com.shiwensoft.frame.admin.api.entity.SysDept;
import com.shiwensoft.frame.admin.api.feign.RemoteDeptService;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * AI 演示文稿项目服务实现。
 */
@Service
@RequiredArgsConstructor
public class AipptProjectServiceImpl implements AipptProjectService {

	private static final String COPY_SUFFIX = StrUtil.SPACE + "副本";

	private static final int TITLE_MAX_LENGTH = 255;

	private static final Set<String> INFOGRAPHIC_TEMPLATES = Set.of(
			"sequence-timeline-plain-text",
			"hierarchy-tree-tech-style-capsule-item",
			"relation-dagre-flow-lr-compact-card",
			"compare-hierarchy-left-right-circle-node-plain-text");

	private static final Pattern INFOGRAPHIC_HEADER = Pattern.compile("^infographic ([a-z0-9-]+)$");

	private static final Pattern INFOGRAPHIC_COLOR = Pattern.compile("^  (?:colorBg|colorPrimary) #[0-9a-fA-F]{6}$");

	private static final Pattern INFOGRAPHIC_PALETTE = Pattern.compile("^  palette(?: #[0-9a-fA-F]{6}){3}$");

	private static final Pattern INFOGRAPHIC_DATA_LINE = Pattern.compile(
			"^(?: {2,}(?:sequences|nodes|relations|compares|root|children)| {2,}- (?:label|id|from) .+| {2,}(?:id|label|desc|from|to) .+| {2,}direction forward)$");

	private final AipptProjectMapper projectMapper;

	private final AipptTemplateMapper templateMapper;

	private final ObjectMapper objectMapper;

	private final Validator validator;

	private final AipptAccessContext accessContext;

	private final RemoteDeptService remoteDeptService;

	private final AipptResourceValidator resourceValidator;

	private final AipptOutlineParser outlineParser;

	private final AipptSlidesValidator slidesValidator;

	private final AipptDocumentFileStore documentFileStore;

	@Override
	public IPage<AipptProjectVO> page(Page<AipptProjectEntity> page, String title, AipptProjectStatusEnum status) {
		IPage<AipptProjectEntity> result = projectMapper.selectProjectPage(page, StrUtil.trim(title), status, tenantId(),
				dataScope());
		fillDisplayNames(result.getRecords());
		return result.convert(this::toVo);
	}

	@Override
	public AipptProjectVO get(Long id) {
		return toVo(requireInScope(id));
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO copy(Long id) {
		AipptProjectEntity source = requireInScope(id);
		AipptProjectEntity copy = copyGenerationFields(source);
		copy.setTitle(appendCopySuffix(source.getTitle()));
		copy.setOwnerId(userId());
		copy.setDeptId(requireDeptId());
		copy.setCreateBy(username());
		copy.setUpdateBy(username());
		copy.setTenantId(tenantId());
		copy.setStatus(source.getStatus());
		copy.setProjectVersion(0);
		copy.setSlidesContent(source.getSlidesContent());
		copy.setCoverUrl(source.getCoverUrl());
		if (source.getStatus() == AipptProjectStatusEnum.EDITABLE) {
			if (StrUtil.isBlank(source.getDocumentUrl())) {
				throw new AipptDataException("源项目 PPTX 文档不存在");
			}
			String key = UUID.randomUUID().toString().replace(StrUtil.DASHED, StrUtil.EMPTY);
			copy.setDocumentKey(key);
			copy.setDocumentUrl(documentFileStore.upload(source.getId(), key,
					documentFileStore.read(source.getDocumentUrl())));
		}
		else {
			copy.setDocumentKey(null);
			copy.setDocumentUrl(null);
		}
		copy.setDelFlag(CommonConstants.STATUS_NORMAL);
		projectMapper.insert(copy);
		return toVo(copy);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public void remove(Long id) {
		requireInScope(id);
		int affected = projectMapper.logicalDelete(id, tenantId());
		if (affected == 0) {
			throw new AipptNotFoundException("演示文稿项目不存在或已被删除");
		}
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO createOutlineDraft(AipptOutlineDraftCommand command) {
		if (command.getOutline() == null) {
			throw new AipptBadRequestException("项目大纲不能为空");
		}
		validateOutlineObject(command.getOutline(), false, null);
		AipptProjectEntity draft = new AipptProjectEntity();
		String outlineContent = writeOutline(command.getOutline());
		validateProjectContent(outlineContent, null);
		parseExpectedNode(outlineContent, "项目大纲", JsonRootType.OBJECT, false);
		draft.setOwnerId(userId());
		draft.setDeptId(requireDeptId());
		draft.setCreateBy(username());
		draft.setUpdateBy(username());
		draft.setTenantId(tenantId());
		draft.setTitle(StrUtil.blankToDefault(command.getTitle(), command.getOutline().getTitle()));
		draft.setTopic(command.getTopic());
		draft.setSupplement(command.getSupplement());
		draft.setRequirementFileName(command.getRequirementFileName());
		draft.setRequirementFileUrl(command.getRequirementFileUrl());
		draft.setRequirementFileContent(command.getRequirementFileContent());
		draft.setOutlineContent(outlineContent);
		draft.setLanguage(command.getLanguage());
		draft.setContentStyle(command.getContentStyle());
		draft.setContentPageCount(command.getContentPageCount());
		draft.setModelName(command.getModelName());
		draft.setTemplateId(command.getTemplateId());
		draft.setTemplateVersion(command.getTemplateVersion());
		draft.setStatus(AipptProjectStatusEnum.DRAFT);
		draft.setProjectVersion(0);
		draft.setDelFlag(CommonConstants.STATUS_NORMAL);
		projectMapper.insert(draft);
		return toVo(draft);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO saveOutlineDraft(Long projectId, AipptOutlineDraftCommand command) {
		if (projectId == null) {
			return createOutlineDraft(command);
		}
		if (command.getOutline() == null) {
			throw new AipptBadRequestException("项目大纲不能为空");
		}
		validateOutlineObject(command.getOutline(), false, projectId);
		String outlineContent = writeOutline(command.getOutline());
		validateProjectContent(outlineContent, null);
		parseExpectedNode(outlineContent, "项目大纲", JsonRootType.OBJECT, false);
		AipptProjectEntity current = requireScopedDraftForUpdate(projectId);

		AipptProjectEntity update = new AipptProjectEntity();
		update.setTitle(StrUtil.blankToDefault(command.getTitle(), command.getOutline().getTitle()));
		update.setTopic(command.getTopic());
		update.setSupplement(command.getSupplement());
		update.setRequirementFileName(command.getRequirementFileName());
		update.setRequirementFileUrl(command.getRequirementFileUrl());
		update.setRequirementFileContent(command.getRequirementFileContent());
		update.setOutlineContent(outlineContent);
		update.setLanguage(command.getLanguage());
		update.setContentStyle(command.getContentStyle());
		update.setContentPageCount(command.getContentPageCount());
		update.setModelName(command.getModelName());
		update.setUpdateBy(username());
		int affected = projectMapper.updateOutlineDraft(update, projectId, tenantId());
		if (affected == 0) {
			handleUpdateFailure(projectId, true);
		}
		copyOutlineGenerationFields(update, current);
		current.setTemplateId(null);
		current.setTemplateVersion(null);
		current.setSlidesContent(null);
		current.setDocumentUrl(null);
		current.setDocumentKey(null);
		current.setProjectVersion(current.getProjectVersion() + 1);
		return toVo(current);
	}

	@Override
	public AipptProjectVO savePlanningDraft(Long projectId, AipptDraftSaveDTO dto) {
		AipptOutlineDraftCommand command = AipptOutlineDraftCommand.builder()
			.title(dto.getTitle())
			.topic(dto.getTitle())
			.supplement(dto.getSupplement())
			.requirementFileName(dto.getRequirementFileName())
			.requirementFileUrl(dto.getRequirementFileUrl())
			.requirementFileContent(dto.getRequirementFileContent())
			.outline(dto.getOutline())
			.language(dto.getLanguage())
			.contentStyle(dto.getContentStyle())
			.contentPageCount(dto.getContentPageCount())
			.modelName(dto.getModelName())
			.build();
		return saveOutlineDraft(projectId, command);
	}

	@Override
	public AipptProjectVO applyOutlineText(Long projectId, AipptOutlineTextApplyDTO dto) {
		AipptOutlineVO outline = outlineParser.parseEditableText(dto.getOutlineText(), dto.getTitle(),
				dto.getCoverSubtitle(), dto.getEndText());
		AipptOutlineDraftCommand command = AipptOutlineDraftCommand.builder()
			.title(dto.getTitle())
			.topic(dto.getTitle())
			.supplement(dto.getSupplement())
			.requirementFileName(dto.getRequirementFileName())
			.requirementFileUrl(dto.getRequirementFileUrl())
			.requirementFileContent(dto.getRequirementFileContent())
			.outline(outline)
			.language(dto.getLanguage())
			.contentStyle(dto.getContentStyle())
			.contentPageCount(dto.getContentPageCount())
			.modelName(dto.getModelName())
			.build();
		return saveOutlineDraft(projectId, command);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptSlidesGenerationContext validateSlidesGeneration(Long projectId, String modelName,
			Long templateId, Integer templateVersion, AipptOutlineVO outline) {
		AipptProjectEntity current = requireScopedDraftForUpdate(projectId);
		validateSlidesState(current, modelName, templateId, templateVersion);
		String outlineContent = validateSlidesOutline(outline, projectId);
		return new AipptSlidesGenerationContext(projectId, modelName, current.getLanguage(),
				current.getContentStyle(), current.getContentPageCount(), templateId, templateVersion,
				outline, outlineParser.toMarkdown(outline), outlineContent, current.getSupplement(),
				current.getRequirementFileContent());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO commitSlidesGeneration(AipptSlidesGenerationContext context, List<AipptSlideVO> slides) {
		AipptProjectEntity current = requireScopedDraftForUpdate(context.projectId());
		validateSlidesState(current, context.modelName(), context.templateId(),
				context.templateVersion());
		AipptOutlineVO outline = parseOutline(context.outlineContent(), false, context.projectId());
		String outlineContent = validateSlidesOutline(outline, context.projectId());
		if (!Objects.equals(outlineContent, context.outlineContent())
				|| !Objects.equals(outlineParser.toMarkdown(outline), context.outlineMarkdown())) {
			throw new AipptBadRequestException("生成期间项目大纲上下文已变化");
		}

		AipptProjectEntity update = new AipptProjectEntity();
		update.setOutlineContent(outlineContent);
		try {
			update.setSlidesContent(objectMapper.writeValueAsString(slides));
		}
		catch (JsonProcessingException exception) {
			throw new AipptDataException("幻灯片快照序列化失败", exception);
		}
		update.setTemplateId(context.templateId());
		update.setTemplateVersion(context.templateVersion());
		update.setUpdateBy(username());
		int affected = projectMapper.commitSlidesGeneration(update, context.projectId(), tenantId());
		if (affected == 0) {
			handleUpdateFailure(context.projectId(), true);
		}
		current.setTemplateId(context.templateId());
		current.setTemplateVersion(context.templateVersion());
		current.setOutlineContent(outlineContent);
		current.setSlidesContent(update.getSlidesContent());
		current.setProjectVersion(current.getProjectVersion() + 1);
		return toVo(current);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO reviewVisual(Long projectId, AipptVisualReviewDTO dto) {
		AipptProjectEntity current = requireScopedDraftForUpdate(projectId);
		if (!Objects.equals(current.getProjectVersion(), dto.getProjectVersion())) {
			throw new AipptStateConflictException("项目内容已更新，请加载最新版本后重试");
		}
		List<AipptSlideVO> slides = parseSlides(current.getSlidesContent(), projectId);
		AipptSlideVO slide = slides.stream().filter(item -> Objects.equals(item.getIndex(), dto.getPageIndex()))
			.findFirst().orElseThrow(() -> new AipptBadRequestException("可视化审阅页面不存在"));
		if (slide.getType() != com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum.CONTENT || slide.getVisual() == null) {
			throw new AipptBadRequestException("该页面不支持可视化审阅");
		}
		AipptVisualPlanVO visual = slide.getVisual();
		switch (dto.getAction()) {
			case APPROVE -> {
				requireInfographic(visual);
				validateSafeInfographicSyntax(dto.getSyntax());
				visual.setSyntax(dto.getSyntax());
				visual.setReviewStatus(AipptVisualReviewStatusEnum.APPROVED);
				visual.setErrorMessage(null);
			}
			case FAIL -> {
				requireInfographic(visual);
				if (StrUtil.isBlank(dto.getErrorMessage())) throw new AipptBadRequestException("可视化失败原因不能为空");
				if (StrUtil.isNotBlank(dto.getSyntax())) validateSafeInfographicSyntax(dto.getSyntax());
				visual.setSyntax(StrUtil.isBlank(dto.getSyntax()) ? null : dto.getSyntax());
				visual.setReviewStatus(AipptVisualReviewStatusEnum.FAILED);
				visual.setErrorMessage(dto.getErrorMessage());
			}
			case CONVERT_TO_TEXT -> {
				visual.setKind(AipptVisualKindEnum.TEXT);
				visual.setReason(StrUtil.isBlank(dto.getErrorMessage())
						? "用户选择使用纯文字表达" : "信息图渲染失败，已自动转为文字页");
				visual.setData(null);
				visual.setSyntax(null);
				visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
				visual.setErrorMessage(null);
			}
		}
		slidesValidator.validateBatch(slides);
		String slidesContent;
		try {
			slidesContent = objectMapper.writeValueAsString(slides);
		}
		catch (JsonProcessingException exception) {
			throw new AipptDataException("可视化审阅结果序列化失败", exception);
		}
		validateProjectContent(current.getOutlineContent(), slidesContent);
		int affected = projectMapper.updateVisualReview(projectId, tenantId(), dto.getProjectVersion(),
				slidesContent, username());
		if (affected == 0) handleUpdateFailure(projectId, true);
		current.setSlidesContent(slidesContent);
		current.setProjectVersion(current.getProjectVersion() + 1);
		current.setUpdateBy(username());
		return toVo(current);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptVisualRegenerationContext validateVisualRegeneration(Long projectId, AipptVisualRegenerateDTO dto) {
		if (dto.getTargetKind() == AipptVisualKindEnum.TEXT) {
			throw new AipptBadRequestException("纯文字转换不需要调用视觉重生成");
		}
		AipptProjectEntity current = requireScopedDraftForUpdate(projectId);
		if (!Objects.equals(current.getProjectVersion(), dto.getProjectVersion())) {
			throw new AipptStateConflictException("项目内容已更新，请加载最新版本后重试");
		}
		if (!Objects.equals(current.getModelName(), dto.getModelName())) {
			throw new AipptBadRequestException("生成模型必须与项目已保存模型一致");
		}
		AipptSlideVO slide = parseSlides(current.getSlidesContent(), projectId).stream()
			.filter(item -> Objects.equals(item.getIndex(), dto.getPageIndex()))
			.findFirst().orElseThrow(() -> new AipptBadRequestException("视觉重生成页面不存在"));
		if (slide.getType() != com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum.CONTENT) {
			throw new AipptBadRequestException("只有内容页可以重生成主可视化");
		}
		return new AipptVisualRegenerationContext(projectId, current.getProjectVersion(), current.getModelName(),
				current.getLanguage(), current.getContentStyle(), dto.getTargetKind(), slide,
				buildVisualEvidenceSource(current));
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptVisualRegenerationDoneVO commitVisualRegeneration(AipptVisualRegenerationContext context,
			AipptSlideVO generated) {
		AipptProjectEntity current = requireScopedDraftForUpdate(context.projectId());
		if (!Objects.equals(current.getProjectVersion(), context.projectVersion())) {
			throw new AipptStateConflictException("项目内容已更新，请加载最新版本后重试");
		}
		List<AipptSlideVO> slides = parseSlides(current.getSlidesContent(), context.projectId());
		AipptSlideVO stored = slides.stream().filter(item -> Objects.equals(item.getIndex(), context.slide().getIndex()))
			.findFirst().orElseThrow(() -> new AipptStateConflictException("页面内容已更新，请加载最新版本后重试"));
		// 只校验项目快照是否被并发修改；正文始终以 stored 为准，不要求模型回写完全一致。
		if (!sameSlideContent(stored, context.slide())) {
			throw new AipptStateConflictException("视觉重生成期间页面内容已变化");
		}
		stored.setVisual(generated.getVisual());
		if (stored.getVisual() == null || (stored.getVisual().getKind() != context.targetKind()
				&& stored.getVisual().getKind() != AipptVisualKindEnum.TEXT)) {
			throw new AipptBadRequestException("生成的可视化类型与用户选择不一致");
		}
		slidesValidator.validateSlide(stored);
		slidesValidator.validateBatch(slides);
		String slidesContent;
		try {
			slidesContent = objectMapper.writeValueAsString(slides);
		}
		catch (JsonProcessingException exception) {
			throw new AipptDataException("视觉重生成结果序列化失败", exception);
		}
		validateProjectContent(current.getOutlineContent(), slidesContent);
		int affected = projectMapper.updateVisualReview(context.projectId(), tenantId(), context.projectVersion(),
				slidesContent, username());
		if (affected == 0) handleUpdateFailure(context.projectId(), true);
		return new AipptVisualRegenerationDoneVO(context.projectVersion() + 1, stored);
	}

	/**
	 * 只使用用户提供或确认的大纲、补充说明和需求文件作为事实依据。
	 * 模型生成的页面正文不得反向成为后续可视化的证据。
	 */
	private String buildVisualEvidenceSource(AipptProjectEntity project) {
		StringBuilder source = new StringBuilder();
		if (StrUtil.isNotBlank(project.getOutlineContent())) {
			AipptOutlineVO outline = parseOutline(project.getOutlineContent(), true, project.getId());
			appendEvidenceLine(source, outlineParser.toMarkdown(outline));
		}
		appendEvidenceLine(source, project.getSupplement());
		appendEvidenceLine(source, project.getRequirementFileContent());
		return source.toString();
	}

	private void appendEvidenceLine(StringBuilder source, String value) {
		if (StrUtil.isBlank(value)) {
			return;
		}
		if (!source.isEmpty()) {
			source.append(StrUtil.LF);
		}
		source.append(value.trim());
	}

	private boolean sameSlideContent(AipptSlideVO left, AipptSlideVO right) {
		return Objects.equals(left.getIndex(), right.getIndex()) && left.getType() == right.getType()
				&& Objects.equals(left.getTitle(), right.getTitle()) && Objects.equals(left.getText(), right.getText())
				&& Objects.equals(left.getItems(), right.getItems());
	}

	private List<AipptSlideVO> parseSlides(String slidesContent, Long projectId) {
		if (StrUtil.isBlank(slidesContent)) throw new AipptStateConflictException("项目尚未生成页面内容");
		try {
			return objectMapper.readerForListOf(AipptSlideVO.class).readValue(slidesContent);
		}
		catch (JsonProcessingException exception) {
			throw new AipptDataException("幻灯片数据格式无效，项目ID：" + projectId, exception);
		}
	}

	private void requireInfographic(AipptVisualPlanVO visual) {
		if (!visual.getKind().isInfographic()) {
			throw new AipptBadRequestException("该页面不是渲染型信息图");
		}
	}

	private void validateSafeInfographicSyntax(String syntax) {
		if (StrUtil.isBlank(syntax)) throw new AipptBadRequestException("信息图生成语法不能为空");
		if (syntax.length() > 100_000) throw new AipptBadRequestException("信息图生成语法大小超限");
		String normalized = syntax.toLowerCase(java.util.Locale.ROOT);
		List<String> unsafeFragments = List.of("http://", "https://", "<script", "<iframe", "foreignobject", "javascript:", "url(", "onload=");
		if (unsafeFragments.stream().anyMatch(normalized::contains)) {
			throw new AipptBadRequestException("信息图生成语法包含不允许的外部或可执行内容");
		}
		String[] lines = syntax.split("\\R", -1);
		if (lines.length < 6 || lines[0].contains("\t")) {
			throw new AipptBadRequestException("信息图生成语法结构无效");
		}
		var header = INFOGRAPHIC_HEADER.matcher(lines[0]);
		if (!header.matches() || !INFOGRAPHIC_TEMPLATES.contains(header.group(1))) {
			throw new AipptBadRequestException("信息图模板不受支持");
		}
		boolean themeSeen = false;
		boolean dataSeen = false;
		for (int index = 1; index < lines.length; index++) {
			String line = lines[index];
			if (line.isBlank() || line.contains("\t") || line.chars().anyMatch(character -> character < 0x20)) {
				throw new AipptBadRequestException("信息图生成语法包含无效行");
			}
			if ("theme".equals(line)) {
				themeSeen = true;
				continue;
			}
			if (INFOGRAPHIC_COLOR.matcher(line).matches() || INFOGRAPHIC_PALETTE.matcher(line).matches()) {
				if (!themeSeen || dataSeen) throw new AipptBadRequestException("信息图主题配置位置无效");
				continue;
			}
			if ("data".equals(line)) {
				if (!themeSeen || dataSeen) throw new AipptBadRequestException("信息图数据段结构无效");
				dataSeen = true;
				continue;
			}
			if (!dataSeen || !INFOGRAPHIC_DATA_LINE.matcher(line).matches()) {
				throw new AipptBadRequestException("信息图生成语法包含未支持的指令");
			}
		}
		if (!themeSeen || !dataSeen) throw new AipptBadRequestException("信息图生成语法缺少主题或数据段");
	}

	private void validateSlidesState(AipptProjectEntity current, String modelName,
			Long templateId, Integer templateVersion) {
		if (!Objects.equals(current.getModelName(), modelName)) {
			throw new AipptBadRequestException("生成模型必须与项目已保存模型一致");
		}
		requireEnabledTemplate(templateId, templateVersion);
		boolean hasTemplateId = current.getTemplateId() != null;
		boolean hasTemplateVersion = current.getTemplateVersion() != null;
		if (hasTemplateId != hasTemplateVersion) {
			throw new AipptDataException("项目模板版本数据不完整");
		}
		if (hasTemplateId && (!Objects.equals(current.getTemplateId(), templateId)
				|| !Objects.equals(current.getTemplateVersion(), templateVersion))) {
			throw new AipptStateConflictException("项目已选择其他模板或模板版本已更新，请重新生成大纲");
		}
	}

	private String validateSlidesOutline(AipptOutlineVO outline, Long projectId) {
		validateOutlineObject(outline, false, projectId);
		outlineParser.validate(outline);
		String outlineContent = writeOutline(outline);
		validateProjectContent(outlineContent, null);
		parseExpectedNode(outlineContent, "项目大纲", JsonRootType.OBJECT, false);
		return outlineContent;
	}

	private AipptProjectEntity requireScopedDraftForUpdate(Long id) {
		requireInScope(id);
		AipptProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(id, tenantId());
		if (project == null || !Objects.equals(project.getDelFlag(), CommonConstants.STATUS_NORMAL)) {
			throw new AipptNotFoundException("演示文稿项目不存在");
		}
		if (project.getStatus() != AipptProjectStatusEnum.DRAFT) {
			throw new AipptStateConflictException("只有草稿项目可以继续生成");
		}
		return project;
	}

	private void copyOutlineGenerationFields(AipptProjectEntity source, AipptProjectEntity target) {
		target.setTitle(source.getTitle());
		target.setTopic(source.getTopic());
		target.setSupplement(source.getSupplement());
		target.setRequirementFileName(source.getRequirementFileName());
		target.setRequirementFileUrl(source.getRequirementFileUrl());
		target.setRequirementFileContent(source.getRequirementFileContent());
		target.setOutlineContent(source.getOutlineContent());
		target.setLanguage(source.getLanguage());
		target.setContentStyle(source.getContentStyle());
		target.setContentPageCount(source.getContentPageCount());
		target.setModelName(source.getModelName());
	}

	private AipptProjectEntity requireInScope(Long id) {
		AipptProjectEntity project = projectMapper.selectInScope(id, tenantId(), dataScope());
		if (project == null) {
			throw new AipptNotFoundException("演示文稿项目不存在");
		}
		return project;
	}

	private void handleUpdateFailure(Long id, boolean requireDraft) {
		AipptProjectEntity current = projectMapper.selectCurrentInTenantForUpdate(id, tenantId());
		if (current == null || !Objects.equals(current.getDelFlag(), CommonConstants.STATUS_NORMAL)) {
			throw new AipptNotFoundException("演示文稿项目不存在");
		}
		if (requireDraft && current.getStatus() != AipptProjectStatusEnum.DRAFT) {
			throw new AipptStateConflictException("只有草稿项目可以完成生成");
		}
		throw new AipptStateConflictException("项目状态已变化，请刷新后重试");
	}

	private AipptProjectEntity copyGenerationFields(AipptProjectEntity source) {
		AipptProjectEntity target = new AipptProjectEntity();
		target.setTopic(source.getTopic());
		target.setSupplement(source.getSupplement());
		target.setRequirementFileName(source.getRequirementFileName());
		target.setRequirementFileUrl(source.getRequirementFileUrl());
		target.setRequirementFileContent(source.getRequirementFileContent());
		target.setOutlineContent(source.getOutlineContent());
		target.setLanguage(source.getLanguage());
		target.setContentStyle(source.getContentStyle());
		target.setContentPageCount(source.getContentPageCount());
		target.setModelName(source.getModelName());
		target.setTemplateId(source.getTemplateId());
		target.setTemplateVersion(source.getTemplateVersion());
		return target;
	}

	private void fillDisplayNames(List<AipptProjectEntity> projects) {
		if (projects == null || projects.isEmpty()) {
			return;
		}
		Map<Long, String> deptNames = loadDeptNames();
		projects.forEach(project -> {
			project.setCreatorName(project.getCreateBy());
			project.setDeptName(deptNames.get(project.getDeptId()));
		});
	}

	private Map<Long, String> loadDeptNames() {
		R<List<SysDept>> response = remoteDeptService.getAllDept(null);
		List<SysDept> departments = response == null ? null : response.getData();
		if (departments == null) {
			return Collections.emptyMap();
		}
		return departments.stream()
			.collect(Collectors.toMap(SysDept::getDeptId, SysDept::getName, (left, right) -> left));
	}

	private AipptProjectVO toVo(AipptProjectEntity entity) {
		AipptProjectVO vo = new AipptProjectVO();
		BeanUtil.copyProperties(entity, vo);
		vo.setOutline(parseOutline(entity.getOutlineContent(), true, entity.getId()));
		return vo;
	}

	private AipptOutlineVO parseOutline(String outlineContent, boolean stored, Long projectId) {
		JsonNode root;
		try {
			root = parseExpectedNode(outlineContent, "项目大纲", JsonRootType.OBJECT, stored);
		}
		catch (AipptDataException exception) {
			throw new AipptDataException(outlineMessage(projectId, exception.getMessage()), exception);
		}
		try {
			AipptOutlineVO outline = objectMapper.treeToValue(root, AipptOutlineVO.class);
			validateOutlineObject(outline, stored, projectId);
			return outline;
		}
		catch (JsonProcessingException exception) {
			throw validationException(stored, outlineMessage(projectId, "不是有效的对象结构"), exception);
		}
	}

	private void validateOutlineObject(AipptOutlineVO outline, boolean stored, Long projectId) {
		if (outline == null) {
			throw validationException(stored, outlineMessage(projectId, "不能为空"), null);
		}
		Set<ConstraintViolation<AipptOutlineVO>> violations = validator.validate(outline);
		if (!violations.isEmpty()) {
			String details = violations.stream()
				.map(ConstraintViolation::getMessage)
				.sorted()
				.collect(Collectors.joining("；"));
			throw validationException(stored, outlineMessage(projectId, details), null);
		}
	}

	private String outlineMessage(Long projectId, String details) {
		return projectId == null ? "项目大纲" + details : "项目大纲数据格式无效，项目ID：" + projectId + "，" + details;
	}

	private JsonNode parseExpectedNode(String content, String fieldName, JsonRootType rootType, boolean stored) {
		if (StrUtil.isBlank(content)) {
			throw validationException(stored, fieldName + "不能为空", null);
		}
		JsonNode root;
		try {
			root = objectMapper.readTree(content);
		}
		catch (JsonProcessingException exception) {
			throw validationException(stored, fieldName + "不是有效的JSON", exception);
		}
		boolean rootMatches = root != null && !root.isNull()
				&& (rootType == JsonRootType.OBJECT ? root.isObject() : root.isArray());
		if (!rootMatches) {
			throw validationException(stored,
					fieldName + (rootType == JsonRootType.OBJECT ? "必须是JSON对象" : "必须是JSON数组"), null);
		}
		try {
			resourceValidator.validateTree(root);
		}
		catch (AipptBadRequestException exception) {
			throw validationException(stored, fieldName + "包含不安全的资源地址", exception);
		}
		return root;
	}

	private void requireEnabledTemplate(Long templateId, Integer templateVersion) {
		AipptTemplateEntity template = templateMapper.selectEnabledVersion(templateId, templateVersion);
		if (template == null) {
			throw new AipptStateConflictException("模板不存在、未启用或版本已更新，请重新选择模板");
		}
	}

	private ProjectContentSize validateProjectContent(String outline, String slides) {
		long outlineBytes = contentBytes(outline);
		long slidesBytes = contentBytes(slides);
		ProjectContentSize contentSize = new ProjectContentSize(outlineBytes, slidesBytes);
		validateProjectContentSize(contentSize);
		return contentSize;
	}

	private void validateProjectContentSize(ProjectContentSize contentSize) {
		for (long fieldBytes : new long[] { contentSize.outlineBytes(), contentSize.slidesBytes() }) {
			if (fieldBytes > AipptConstants.PROJECT_CONTENT_MAX_BYTES) {
				throw new AipptBadRequestException("项目内容大小超限：单个字段不能超过5MB");
			}
		}
		if (contentSize.totalBytes() > AipptConstants.PROJECT_CONTENT_MAX_BYTES) {
			throw new AipptBadRequestException("项目内容大小超限：合计不能超过5MB");
		}
	}

	private long contentBytes(String content) {
		return content == null ? 0 : content.getBytes(StandardCharsets.UTF_8).length;
	}

	private RuntimeException validationException(boolean stored, String message, Throwable cause) {
		if (stored) {
			return cause == null ? new AipptDataException(message) : new AipptDataException(message, cause);
		}
		return cause == null ? new AipptBadRequestException(message) : new AipptBadRequestException(message, cause);
	}

	private String appendCopySuffix(String title) {
		return StrUtil.subPre(title, TITLE_MAX_LENGTH - COPY_SUFFIX.length()) + COPY_SUFFIX;
	}

	private String writeOutline(AipptOutlineVO outline) {
		try {
			return objectMapper.writeValueAsString(outline);
		}
		catch (JsonProcessingException exception) {
			throw new AipptDataException("项目大纲序列化失败", exception);
		}
	}

	private Long tenantId() {
		return accessContext.tenantId();
	}

	private Long userId() {
		return accessContext.userId();
	}

	private Long requireDeptId() {
		Long deptId = accessContext.deptId();
		if (deptId == null) {
			throw new AipptDataException("当前用户未配置主部门，无法创建演示文稿项目");
		}
		return deptId;
	}

	private String username() {
		return accessContext.username();
	}

	private DataScope dataScope() {
		return DataScope.of();
	}

	private enum JsonRootType {
		OBJECT, ARRAY
	}

	private record ProjectContentSize(long outlineBytes, long slidesBytes) {

		private long totalBytes() {
			return outlineBytes + slidesBytes;
		}

	}

}
