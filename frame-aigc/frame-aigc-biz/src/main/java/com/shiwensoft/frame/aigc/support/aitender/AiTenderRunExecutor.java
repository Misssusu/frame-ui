package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.entity.AiTenderItemEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderRunEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSourceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderSectionTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderWriteStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiTenderItemMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderProjectMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderRunMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderSectionMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderSourceMapper;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderErrorSanitizer;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderModelGenerationService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderReferenceService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderRunInputSnapshot;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderStructuredOutputParser;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderVersionPolicy;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderVisualService;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AI 投标异步运行执行器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiTenderRunExecutor {

	private static final String STALE_RESULT_MESSAGE = "项目内容已更新，本次迟到结果已拒绝";

	private final AiTenderProjectMapper projectMapper;

	private final AiTenderSourceMapper sourceMapper;

	private final AiTenderItemMapper itemMapper;

	private final AiTenderSectionMapper sectionMapper;

	private final AiTenderRunMapper runMapper;

	private final AiTenderModelGenerationService modelGenerationService;

	private final AiTenderReferenceService referenceService;

	private final AiTenderVisualService visualService;

	private final AiTenderVersionPolicy versionPolicy;

	private final ObjectMapper objectMapper;

	private final TransactionTemplate transactionTemplate;

	/**
	 * 在事务提交后异步执行运行记录。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 */
	@Async
	public void execute(Long runId, Long tenantId) {
		try {
			TenantBroker.runAs(tenantId, ignored -> doExecute(runId, tenantId));
		}
		catch (Exception exception) {
			log.error("AI 投标任务{}租户上下文执行失败", runId, exception);
			failDispatch(runId, tenantId, exception);
		}
	}

	/**
	 * 收口线程池拒绝或租户上下文初始化失败的任务。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 * @param cause 调度失败原因
	 */
	public void failDispatch(Long runId, Long tenantId, Throwable cause) {
		failInTenant(runId, tenantId, new AiTenderDataException("AI 投标任务调度失败，请稍后重试", cause));
	}

	/**
	 * 收口超过运行时限且已无法由原执行线程继续维护状态的任务。
	 * @param runId 运行 ID
	 * @param tenantId 租户 ID
	 */
	public void failStale(Long runId, Long tenantId) {
		failInTenant(runId, tenantId, new AiTenderDataException("AI 投标任务执行超时，请重新发起"));
	}

	private void failInTenant(Long runId, Long tenantId, Throwable cause) {
		try {
			TenantBroker.runAs(tenantId, ignored -> fail(runId, tenantId, null, cause));
		}
		catch (Exception exception) {
			log.error("AI 投标任务{}无法切换租户以收口失败状态", runId, exception);
		}
	}

	void doExecute(Long runId, Long tenantId) {
		RunContext context = null;
		try {
			context = transactionTemplate.execute(status -> claim(runId, tenantId));
			if (context == null) {
				return;
			}
			if (context.run().getRunType() == AiTenderRunTypeEnum.WRITE_ALL) {
				executeWriteAll(context, tenantId);
				return;
			}
			GeneratedResult generated = generate(context);
			RunContext finalContext = context;
			Boolean committed = transactionTemplate.execute(status -> commitResult(finalContext, generated, tenantId));
			if (!Boolean.TRUE.equals(committed)) {
				log.info("AI 投标任务{}结果未提交，运行记录已不处于可提交状态", runId);
			}
		}
		catch (Exception exception) {
			log.error("AI 投标任务{}执行失败", runId, exception);
			fail(runId, tenantId, context == null ? null : context.snapshot(), exception);
		}
	}

	private RunContext claim(Long runId, Long tenantId) {
		AiTenderRunEntity run = runMapper.selectCurrentInTenantForUpdate(runId, tenantId);
		if (run == null || run.getStatus() != AiTenderRunStatusEnum.PENDING) {
			return null;
		}
		LocalDateTime startTime = LocalDateTime.now();
		if (runMapper.markRunning(runId, tenantId, startTime) != 1) {
			return null;
		}
		run.setStatus(AiTenderRunStatusEnum.RUNNING);
		run.setProgress(5);
		run.setStartTime(startTime);
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(run.getProjectId(), tenantId);
		if (project == null) {
			throw new AiTenderDataException("AI 投标项目不存在或已删除");
		}
		AiTenderRunInputSnapshot snapshot = readSnapshot(run.getInputSnapshotJson());
		if (!Objects.equals(snapshot.projectId(), run.getProjectId()) || snapshot.runType() != run.getRunType()
				|| !Objects.equals(snapshot.sectionId(), run.getSectionId())
				|| !versionPolicy.matches(project, snapshot.versions())) {
			throw new AiTenderDataException(STALE_RESULT_MESSAGE);
		}
		AiTenderSourceEntity source = sourceMapper.selectLatest(project.getId(), tenantId);
		if (source == null || !Objects.equals(source.getFileHash(), snapshot.sourceHash())) {
			throw new AiTenderDataException(STALE_RESULT_MESSAGE);
		}
		List<AiTenderItemEntity> items = itemMapper.selectByProject(project.getId(), tenantId);
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(project.getId(), tenantId);
		if (snapshot.sectionId() != null) {
			AiTenderSectionEntity section = sections.stream()
				.filter(candidate -> Objects.equals(candidate.getId(), snapshot.sectionId()))
				.findFirst()
				.orElseThrow(() -> new AiTenderDataException(STALE_RESULT_MESSAGE));
			if (!Objects.equals(value(section.getContentVersion()), snapshot.sectionContentVersion())) {
				throw new AiTenderDataException(STALE_RESULT_MESSAGE);
			}
		}
		return new RunContext(run, project, source, List.copyOf(items), List.copyOf(sections), snapshot);
	}

	private GeneratedResult generate(RunContext context) {
		return switch (context.run().getRunType()) {
			case INTERPRET -> {
				AiTenderStructuredOutputParser.InterpretationResult result = modelGenerationService
					.interpret(context.run().getModelName(), context.source());
				yield new GeneratedResult(result, writeJson(result, "招标文件解读结果"));
			}
			case EXTRACT -> {
				AiTenderStructuredOutputParser.ExtractionResult result = modelGenerationService.extract(
						context.run().getModelName(), context.source(), context.project().getInterpretationContent());
				yield new GeneratedResult(result, writeJson(result, "招标要求提取结果"));
			}
			case OUTLINE -> {
				List<AiTenderItemEntity> requirements = context.items()
					.stream()
					.filter(item -> item.getItemType() != AiTenderItemTypeEnum.RISK)
					.toList();
				String references = referenceService.recall(context.project().getId(), outlineQuery(requirements),
						context.project().getTenantId(), context.snapshot().roleIds(),
						context.snapshot().visibilitySubject());
				AiTenderStructuredOutputParser.OutlineResult result = modelGenerationService
					.outline(context.run().getModelName(), requirements, references);
				yield new GeneratedResult(result, writeJson(result, "标书大纲结果"));
			}
			case WRITE_SECTION -> {
				AiTenderSectionEntity section = requireSection(context, context.run().getSectionId());
				String references = referenceService.recall(context.project().getId(),
						sectionQuery(section, context.items()), context.project().getTenantId(),
						context.snapshot().roleIds(), context.snapshot().visibilitySubject());
				String content = modelGenerationService.writeSection(context.run().getModelName(), context.project(),
						context.source(), context.items(), section, context.sections(), references);
				Map<Long, String> result = Map.of(section.getId(), content);
				yield new GeneratedResult(result, writingSummary(result));
			}
			case WRITE_ALL -> throw new IllegalStateException("批量章节撰写应由增量执行流程处理");
			case CHECK -> {
				List<AiTenderItemEntity> disqualifications = context.items()
					.stream()
					.filter(item -> item.getItemType() == AiTenderItemTypeEnum.DISQUALIFICATION)
					.toList();
				AiTenderStructuredOutputParser.RiskResult result = modelGenerationService
					.check(context.run().getModelName(), disqualifications, context.sections());
				yield new GeneratedResult(result, writeJson(result, "废标风险检查结果"));
			}
		};
	}

	private boolean commitResult(RunContext context, GeneratedResult generated, Long tenantId) {
		AiTenderRunEntity run = runMapper.selectCurrentInTenantForUpdate(context.run().getRunId(), tenantId);
		if (run == null || run.getStatus() != AiTenderRunStatusEnum.RUNNING) {
			return false;
		}
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(run.getProjectId(), tenantId);
		if (!currentInputStillMatches(project, context.snapshot(), tenantId)) {
			markRunFailed(run, STALE_RESULT_MESSAGE);
			return false;
		}
		String username = run.getCreateBy();
		switch (run.getRunType()) {
			case INTERPRET -> commitInterpretation(project,
					(AiTenderStructuredOutputParser.InterpretationResult) generated.value(), username, tenantId);
			case EXTRACT ->
				commitExtraction(project, (AiTenderStructuredOutputParser.ExtractionResult) generated.value(),
						context.source(), username, tenantId);
			case OUTLINE -> commitOutline(project, (AiTenderStructuredOutputParser.OutlineResult) generated.value(),
					context.items(), username, tenantId);
			case WRITE_SECTION -> commitWriting(project, castWritingResult(generated.value()), run, username, tenantId);
			case WRITE_ALL -> throw new AiTenderDataException("批量章节撰写不能进入一次性提交流程");
			case CHECK -> commitRisks(project, (AiTenderStructuredOutputParser.RiskResult) generated.value(),
					context.source(), username, tenantId);
		}
		run.setStatus(AiTenderRunStatusEnum.SUCCEEDED);
		run.setProgress(100);
		run.setResultSnapshotJson(generated.snapshotJson());
		run.setErrorMessage(null);
		finishRun(run);
		if (runMapper.updateById(run) != 1) {
			throw new AiTenderDataException("AI 投标任务结果状态保存失败");
		}
		return true;
	}

	private void executeWriteAll(RunContext context, Long tenantId) {
		List<AiTenderSectionEntity> targets = leafSections(context.sections()).stream()
			.filter(this::needsWriting)
			.toList();
		if (CollUtil.isEmpty(targets)) {
			throw new AiTenderDataException("所有叶子章节均已完成，无需重复生成");
		}
		Map<Long, String> generated = new LinkedHashMap<>();
		for (int index = 0; index < targets.size(); index++) {
			AiTenderSectionEntity section = targets.get(index);
			String references = referenceService.recall(context.project().getId(),
					sectionQuery(section, context.items()), tenantId, context.snapshot().roleIds(),
					context.snapshot().visibilitySubject());
			String content = modelGenerationService.writeSection(context.run().getModelName(), context.project(),
					context.source(), context.items(), section, context.sections(), references);
			int progress = 5 + (int) Math.floor((index + 1) * 90D / targets.size());
			Boolean committed = transactionTemplate
				.execute(status -> commitWriteAllSection(context, section, content, progress, tenantId));
			if (!Boolean.TRUE.equals(committed)) {
				log.info("AI 投标批量撰写任务{}已停止，章节{}结果未提交", context.run().getRunId(), section.getId());
				return;
			}
			generated.put(section.getId(), content);
		}
		Boolean finished = transactionTemplate.execute(status -> finishWriteAll(context, generated, tenantId));
		if (!Boolean.TRUE.equals(finished)) {
			log.info("AI 投标批量撰写任务{}未完成最终状态提交", context.run().getRunId());
		}
	}

	private boolean commitWriteAllSection(RunContext context, AiTenderSectionEntity expectedSection, String content,
			int progress, Long tenantId) {
		AiTenderRunEntity run = runMapper.selectCurrentInTenantForUpdate(context.run().getRunId(), tenantId);
		if (run == null || run.getStatus() != AiTenderRunStatusEnum.RUNNING) {
			return false;
		}
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(run.getProjectId(), tenantId);
		if (!currentInputStillMatches(project, context.snapshot(), tenantId)) {
			markRunFailed(run, STALE_RESULT_MESSAGE);
			return false;
		}
		AiTenderSectionEntity current = sectionMapper.selectByIdInProject(expectedSection.getId(), run.getProjectId(),
				tenantId);
		if (current == null
				|| !Objects.equals(value(current.getContentVersion()), value(expectedSection.getContentVersion()))
				|| !needsWriting(current)) {
			markRunFailed(run, STALE_RESULT_MESSAGE);
			return false;
		}
		current.setContentMd(content);
		current.setWriteStatus(AiTenderWriteStatusEnum.COMPLETED);
		current.setContentVersion(Math.incrementExact(value(current.getContentVersion())));
		current.setLastRunId(run.getRunId());
		current.setUpdateBy(run.getCreateBy());
		if (sectionMapper.updateById(current) != 1) {
			throw new AiTenderDataException("生成的章节正文保存失败");
		}
		visualService.schedule(project, current, tenantId, run.getCreateBy());
		expectedSection.setContentMd(current.getContentMd());
		expectedSection.setWriteStatus(current.getWriteStatus());
		expectedSection.setContentVersion(current.getContentVersion());
		expectedSection.setLastRunId(current.getLastRunId());
		itemMapper.logicalDeleteByProjectAndTypes(project.getId(), tenantId, List.of(AiTenderItemTypeEnum.RISK));
		run.setProgress(Math.min(95, progress));
		run.setUpdateBy(run.getCreateBy());
		if (runMapper.updateById(run) != 1) {
			throw new AiTenderDataException("批量章节撰写进度保存失败");
		}
		return true;
	}

	private boolean finishWriteAll(RunContext context, Map<Long, String> generated, Long tenantId) {
		AiTenderRunEntity run = runMapper.selectCurrentInTenantForUpdate(context.run().getRunId(), tenantId);
		if (run == null || run.getStatus() != AiTenderRunStatusEnum.RUNNING) {
			return false;
		}
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(run.getProjectId(), tenantId);
		if (!currentInputStillMatches(project, context.snapshot(), tenantId)) {
			markRunFailed(run, STALE_RESULT_MESSAGE);
			return false;
		}
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(project.getId(), tenantId);
		Map<Long, AiTenderSectionEntity> sectionsById = sections.stream()
			.collect(Collectors.toMap(AiTenderSectionEntity::getId, section -> section));
		boolean generatedPersisted = generated.keySet().stream().allMatch(sectionId -> {
			AiTenderSectionEntity section = sectionsById.get(sectionId);
			return section != null && section.getWriteStatus() == AiTenderWriteStatusEnum.COMPLETED
					&& StrUtil.isNotBlank(section.getContentMd())
					&& Objects.equals(section.getLastRunId(), run.getRunId());
		});
		if (!generatedPersisted) {
			markRunFailed(run, STALE_RESULT_MESSAGE);
			return false;
		}
		boolean complete = leafSections(sections).stream().allMatch(section -> !needsWriting(section));
		versionPolicy.invalidateFromDocument(project);
		saveProject(project, complete ? AiTenderProjectStatusEnum.DRAFT_READY : AiTenderProjectStatusEnum.OUTLINE_READY,
				run.getCreateBy());
		run.setStatus(AiTenderRunStatusEnum.SUCCEEDED);
		run.setProgress(100);
		run.setResultSnapshotJson(writingSummary(generated));
		run.setErrorMessage(null);
		finishRun(run);
		if (runMapper.updateById(run) != 1) {
			throw new AiTenderDataException("AI 投标任务结果状态保存失败");
		}
		return true;
	}

	private void commitInterpretation(AiTenderProjectEntity project,
			AiTenderStructuredOutputParser.InterpretationResult result, String username, Long tenantId) {
		project.setInterpretationContent(writeJson(result, "招标文件解读结果"));
		itemMapper.logicalDeleteByProject(project.getId(), tenantId);
		sectionMapper.logicalDeleteByProject(project.getId(), tenantId);
		versionPolicy.invalidateFromInterpretation(project);
		saveProject(project, AiTenderProjectStatusEnum.INTERPRETED, username);
	}

	private void commitExtraction(AiTenderProjectEntity project, AiTenderStructuredOutputParser.ExtractionResult result,
			AiTenderSourceEntity source, String username, Long tenantId) {
		itemMapper.logicalDeleteByProject(project.getId(), tenantId);
		sectionMapper.logicalDeleteByProject(project.getId(), tenantId);
		int index = 0;
		for (AiTenderStructuredOutputParser.ExtractionItem item : result.items()) {
			AiTenderItemEntity entity = new AiTenderItemEntity();
			entity.setId(IdUtil.getSnowflakeNextId());
			entity.setProjectId(project.getId());
			entity.setSourceId(source.getId());
			entity.setItemType(AiTenderItemTypeEnum.valueOf(item.itemType()));
			entity.setItemCode(item.itemCode());
			entity.setTitle(item.title());
			entity.setContent(item.content());
			entity.setMandatory(item.mandatory());
			entity.setMaxScore(item.maxScore());
			entity.setSeverity(item.severity() == null ? null : AiTenderRiskSeverityEnum.valueOf(item.severity()));
			entity.setEvidenceText(item.evidenceText());
			entity.setSourceLocator(item.sourceLocator());
			entity.setSortOrder(index++);
			fillAudit(entity, tenantId, username);
			insertItem(entity);
		}
		versionPolicy.invalidateFromRequirements(project);
		saveProject(project, AiTenderProjectStatusEnum.REQUIREMENTS_READY, username);
	}

	private void commitOutline(AiTenderProjectEntity project, AiTenderStructuredOutputParser.OutlineResult result,
			List<AiTenderItemEntity> items, String username, Long tenantId) {
		Set<Long> validItemIds = items.stream()
			.filter(item -> item.getItemType() != AiTenderItemTypeEnum.RISK)
			.map(AiTenderItemEntity::getId)
			.collect(Collectors.toSet());
		validateGeneratedOutlineSources(result.nodes(), validItemIds);
		sectionMapper.logicalDeleteByProject(project.getId(), tenantId);
		itemMapper.logicalDeleteByProjectAndTypes(project.getId(), tenantId, List.of(AiTenderItemTypeEnum.RISK));
		persistGeneratedOutline(project.getId(), null, result.nodes(), StrUtil.EMPTY, username, tenantId);
		versionPolicy.invalidateFromOutline(project);
		saveProject(project, AiTenderProjectStatusEnum.OUTLINE_READY, username);
	}

	private void commitWriting(AiTenderProjectEntity project, Map<Long, String> generated, AiTenderRunEntity run,
			String username, Long tenantId) {
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(project.getId(), tenantId);
		Set<Long> leafIds = leafSections(sections).stream()
			.map(AiTenderSectionEntity::getId)
			.collect(Collectors.toSet());
		if (CollUtil.isEmpty(generated) || !leafIds.containsAll(generated.keySet())) {
			throw new AiTenderDataException("生成的章节结果与当前大纲不一致");
		}
		for (Map.Entry<Long, String> entry : generated.entrySet()) {
			AiTenderSectionEntity section = sections.stream()
				.filter(candidate -> Objects.equals(candidate.getId(), entry.getKey()))
				.findFirst()
				.orElseThrow(() -> new AiTenderDataException(STALE_RESULT_MESSAGE));
			section.setContentMd(entry.getValue());
			section.setWriteStatus(AiTenderWriteStatusEnum.COMPLETED);
			section.setContentVersion(Math.incrementExact(value(section.getContentVersion())));
			section.setLastRunId(run.getRunId());
			section.setUpdateBy(username);
			if (sectionMapper.updateById(section) != 1) {
				throw new AiTenderDataException("生成的章节正文保存失败");
			}
			visualService.schedule(project, section, tenantId, username);
		}
		itemMapper.logicalDeleteByProjectAndTypes(project.getId(), tenantId, List.of(AiTenderItemTypeEnum.RISK));
		versionPolicy.invalidateFromDocument(project);
		boolean complete = leafSections(sections).stream()
			.allMatch(section -> generated.containsKey(section.getId()) || StrUtil.isNotBlank(section.getContentMd()));
		saveProject(project, complete ? AiTenderProjectStatusEnum.DRAFT_READY : AiTenderProjectStatusEnum.OUTLINE_READY,
				username);
	}

	private void commitRisks(AiTenderProjectEntity project, AiTenderStructuredOutputParser.RiskResult result,
			AiTenderSourceEntity source, String username, Long tenantId) {
		itemMapper.logicalDeleteByProjectAndTypes(project.getId(), tenantId, List.of(AiTenderItemTypeEnum.RISK));
		int index = 0;
		for (AiTenderStructuredOutputParser.RiskItem risk : result.risks()) {
			AiTenderItemEntity entity = new AiTenderItemEntity();
			entity.setId(IdUtil.getSnowflakeNextId());
			entity.setProjectId(project.getId());
			entity.setSourceId(source.getId());
			entity.setItemType(AiTenderItemTypeEnum.RISK);
			entity.setTitle(StrUtil.blankToDefault(risk.title(), "风险提示"));
			entity.setContent(risk.reason());
			entity.setMandatory(true);
			entity.setSeverity(StrUtil.isBlank(risk.severity()) ? AiTenderRiskSeverityEnum.MEDIUM
					: AiTenderRiskSeverityEnum.valueOf(risk.severity()));
			entity.setSourceLocator(risk.sourceLocator());
			entity.setEvidenceText(risk.evidence());
			entity.setReason(risk.reason());
			entity.setSuggestion(risk.suggestion());
			entity.setSortOrder(index++);
			fillAudit(entity, tenantId, username);
			insertItem(entity);
		}
		versionPolicy.invalidateFromProject(project);
		saveProject(project, AiTenderProjectStatusEnum.CHECKED, username);
	}

	private boolean currentInputStillMatches(AiTenderProjectEntity project, AiTenderRunInputSnapshot snapshot,
			Long tenantId) {
		if (!versionPolicy.matches(project, snapshot.versions())) {
			return false;
		}
		AiTenderSourceEntity source = sourceMapper.selectLatest(snapshot.projectId(), tenantId);
		if (source == null || !Objects.equals(source.getFileHash(), snapshot.sourceHash())) {
			return false;
		}
		if (snapshot.sectionId() == null) {
			return true;
		}
		AiTenderSectionEntity section = sectionMapper.selectByIdInProject(snapshot.sectionId(), snapshot.projectId(),
				tenantId);
		return section != null && Objects.equals(value(section.getContentVersion()), snapshot.sectionContentVersion());
	}

	private void fail(Long runId, Long tenantId, AiTenderRunInputSnapshot knownSnapshot, Throwable error) {
		try {
			transactionTemplate.executeWithoutResult(status -> {
				AiTenderRunEntity run = runMapper.selectCurrentInTenantForUpdate(runId, tenantId);
				if (run == null || run.getStatus() == AiTenderRunStatusEnum.SUCCEEDED
						|| run.getStatus() == AiTenderRunStatusEnum.FAILED) {
					return;
				}
				String safeMessage = AiTenderErrorSanitizer.safeMessage(error);
				markRunFailed(run, safeMessage);
				AiTenderRunInputSnapshot snapshot = knownSnapshot;
				if (snapshot == null) {
					try {
						snapshot = readSnapshot(run.getInputSnapshotJson());
					}
					catch (RuntimeException ignored) {
						snapshot = null;
					}
				}
				AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(run.getProjectId(),
						tenantId);
				if (project != null && snapshot != null && versionPolicy.matches(project, snapshot.versions())) {
					project.setStatus(AiTenderProjectStatusEnum.FAILED);
					project.setErrorMessage(safeMessage);
					project.setUpdateBy(run.getCreateBy());
					if (projectMapper.saveWorkflowState(project, tenantId) != 1) {
						throw new AiTenderDataException("AI 投标失败状态保存失败");
					}
				}
			});
		}
		catch (Exception failure) {
			log.error("AI 投标任务{}失败状态收口异常", runId, failure);
		}
	}

	private void markRunFailed(AiTenderRunEntity run, String message) {
		run.setStatus(AiTenderRunStatusEnum.FAILED);
		run.setErrorMessage(message);
		finishRun(run);
		if (runMapper.updateById(run) != 1) {
			throw new AiTenderDataException("AI 投标任务失败状态保存失败");
		}
	}

	private void finishRun(AiTenderRunEntity run) {
		LocalDateTime end = LocalDateTime.now();
		run.setEndTime(end);
		run.setDurationMs(
				run.getStartTime() == null ? 0L : Math.max(0L, Duration.between(run.getStartTime(), end).toMillis()));
	}

	private void saveProject(AiTenderProjectEntity project, AiTenderProjectStatusEnum status, String username) {
		project.setStatus(status);
		project.setErrorMessage(null);
		project.setUpdateBy(username);
		if (projectMapper.saveWorkflowState(project, project.getTenantId()) != 1) {
			throw new AiTenderDataException("AI 投标项目结果保存失败");
		}
	}

	private void persistGeneratedOutline(Long projectId, Long parentId,
			List<AiTenderStructuredOutputParser.OutlineNode> nodes, String parentNo, String username, Long tenantId) {
		for (int index = 0; index < nodes.size(); index++) {
			AiTenderStructuredOutputParser.OutlineNode node = nodes.get(index);
			boolean leaf = CollUtil.isEmpty(node.children());
			String sectionNo = StrUtil.isBlank(parentNo) ? String.valueOf(index + 1) : parentNo + "." + (index + 1);
			AiTenderSectionEntity entity = new AiTenderSectionEntity();
			entity.setId(IdUtil.getSnowflakeNextId());
			entity.setProjectId(projectId);
			entity.setParentId(parentId);
			entity.setSourceItemId(leaf ? node.sourceItemId() : null);
			entity.setSectionNo(sectionNo);
			entity.setTitle(node.title());
			entity.setSectionType(leaf ? AiTenderSectionTypeEnum.CONTENT : AiTenderSectionTypeEnum.GROUP);
			entity.setLevel(node.level());
			entity.setSortOrder(index);
			entity.setPlanJson(leaf ? writeJson(Map.of("instructions", node.plan()), "章节撰写规划") : null);
			entity.setWriteStatus(AiTenderWriteStatusEnum.PENDING);
			entity.setContentVersion(0);
			fillAudit(entity, tenantId, username);
			if (sectionMapper.insert(entity) != 1) {
				throw new AiTenderDataException("生成的标书大纲保存失败");
			}
			if (!leaf) {
				persistGeneratedOutline(projectId, entity.getId(), node.children(), sectionNo, username, tenantId);
			}
		}
	}

	private void validateGeneratedOutlineSources(List<AiTenderStructuredOutputParser.OutlineNode> nodes,
			Set<Long> validItemIds) {
		for (AiTenderStructuredOutputParser.OutlineNode node : nodes) {
			if (CollUtil.isEmpty(node.children())) {
				if (!validItemIds.contains(node.sourceItemId())) {
					throw new AiTenderDataException("生成的大纲引用了当前项目之外的条目");
				}
			}
			else {
				validateGeneratedOutlineSources(node.children(), validItemIds);
			}
		}
	}

	private AiTenderRunInputSnapshot readSnapshot(String json) {
		try {
			return objectMapper.readValue(json, AiTenderRunInputSnapshot.class);
		}
		catch (JsonProcessingException exception) {
			throw new AiTenderDataException("AI 投标运行输入快照损坏", exception);
		}
	}

	private String writingSummary(Map<Long, String> generated) {
		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put("sectionIds", generated.keySet());
		summary.put("sectionCount", generated.size());
		summary.put("characterCount", generated.values().stream().mapToInt(String::length).sum());
		return writeJson(summary, "章节撰写摘要");
	}

	private String outlineQuery(List<AiTenderItemEntity> items) {
		return items.stream()
			.map(item -> StrUtil.join(StrUtil.SPACE, item.getTitle(), item.getContent()))
			.collect(Collectors.joining(StrUtil.LF));
	}

	private String sectionQuery(AiTenderSectionEntity section, List<AiTenderItemEntity> items) {
		String requirement = items.stream()
			.filter(item -> Objects.equals(item.getId(), section.getSourceItemId()))
			.map(item -> StrUtil.join(StrUtil.SPACE, item.getTitle(), item.getContent()))
			.findFirst()
			.orElse(StrUtil.EMPTY);
		return StrUtil.join(StrUtil.LF, section.getSectionNo(), section.getTitle(), section.getPlanJson(), requirement);
	}

	private String writeJson(Object value, String name) {
		try {
			String json = objectMapper.writeValueAsString(value);
			if (json.length() > AiTenderStructuredOutputParser.MAX_OUTPUT_BYTES
					|| json.getBytes(StandardCharsets.UTF_8).length > AiTenderStructuredOutputParser.MAX_OUTPUT_BYTES) {
				throw new AiTenderDataException(name + "大小超限");
			}
			return json;
		}
		catch (JsonProcessingException exception) {
			throw new AiTenderDataException(name + "序列化失败", exception);
		}
	}

	private AiTenderSectionEntity requireSection(RunContext context, Long sectionId) {
		return context.sections()
			.stream()
			.filter(section -> Objects.equals(section.getId(), sectionId))
			.findFirst()
			.orElseThrow(() -> new AiTenderDataException(STALE_RESULT_MESSAGE));
	}

	private List<AiTenderSectionEntity> leafSections(List<AiTenderSectionEntity> sections) {
		Set<Long> parentIds = sections.stream()
			.map(AiTenderSectionEntity::getParentId)
			.filter(Objects::nonNull)
			.collect(Collectors.toCollection(HashSet::new));
		return sections.stream().filter(section -> !parentIds.contains(section.getId())).toList();
	}

	private boolean needsWriting(AiTenderSectionEntity section) {
		return section.getWriteStatus() != AiTenderWriteStatusEnum.COMPLETED || StrUtil.isBlank(section.getContentMd());
	}

	@SuppressWarnings("unchecked")
	private Map<Long, String> castWritingResult(Object value) {
		return (Map<Long, String>) value;
	}

	private void insertItem(AiTenderItemEntity entity) {
		if (itemMapper.insert(entity) != 1) {
			throw new AiTenderDataException("AI 投标结构化条目保存失败");
		}
	}

	private void fillAudit(AiTenderItemEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private void fillAudit(AiTenderSectionEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private int value(Integer version) {
		return version == null ? 0 : version;
	}

	private record RunContext(AiTenderRunEntity run, AiTenderProjectEntity project, AiTenderSourceEntity source,
			List<AiTenderItemEntity> items, List<AiTenderSectionEntity> sections, AiTenderRunInputSnapshot snapshot) {
	}

	private record GeneratedResult(Object value, String snapshotJson) {
	}

}
