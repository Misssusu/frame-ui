package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.aitender.AiTenderRunExecutor;

import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.dto.AiTenderItemSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderOutlineSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderReferenceDatasetsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRequirementsSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRunStartDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSectionSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSettingsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderVisualStatusDTO;
import com.shiwensoft.frame.aigc.entity.AiTenderItemEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderRunEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSourceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderSectionTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderSourceTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderWriteStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiTenderItemMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderProjectMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceChunkMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderRunMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderSectionMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderSourceMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderVisualMapper;
import com.shiwensoft.frame.aigc.service.AiTenderWorkflowService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderAccessContext;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderDocumentContent;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderDocxExporter;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderRunInputSnapshot;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderReferenceService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderSourceDocumentParser;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderVersionPolicy;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderVisualService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderVisualAsset;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderStateConflictException;
import com.shiwensoft.frame.aigc.vo.AiTenderItemVO;
import com.shiwensoft.frame.aigc.vo.AiTenderProjectVO;
import com.shiwensoft.frame.aigc.vo.AiTenderReferenceVO;
import com.shiwensoft.frame.aigc.vo.AiTenderRunVO;
import com.shiwensoft.frame.aigc.vo.AiTenderSectionVO;
import com.shiwensoft.frame.aigc.vo.AiTenderSourceVO;
import com.shiwensoft.frame.aigc.vo.AiTenderWorkspaceVO;
import com.shiwensoft.frame.aigc.vo.AiTenderVisualVO;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * AI 投标持久化工作流实现。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiTenderWorkflowServiceImpl implements AiTenderWorkflowService {

	private static final int PROJECT_NAME_MAX_LENGTH = 120;

	private static final int MODEL_NAME_MAX_LENGTH = 128;

	private static final int MAX_OUTLINE_NODE_COUNT = 1000;

	private static final int MAX_OUTLINE_DEPTH = 8;

	private static final int MAX_SECTION_CONTENT_CHARS = 500_000;

	private static final int MAX_WRITE_ALL_SECTIONS = 100;

	private static final Duration PENDING_RETRY_DELAY = Duration.ofSeconds(30);

	private static final Duration DEFAULT_STALE_RUN_TIMEOUT = Duration.ofHours(2);

	private static final Duration WRITE_ALL_STALE_RUN_TIMEOUT = Duration.ofHours(24);

	private static final Set<AiTenderItemTypeEnum> EDITABLE_REQUIREMENT_TYPES = EnumSet
		.of(AiTenderItemTypeEnum.REQUIREMENT, AiTenderItemTypeEnum.SCORE, AiTenderItemTypeEnum.DISQUALIFICATION);

	private final AiTenderProjectMapper projectMapper;

	private final AiTenderSourceMapper sourceMapper;

	private final AiTenderItemMapper itemMapper;

	private final AiTenderSectionMapper sectionMapper;

	private final AiTenderRunMapper runMapper;

	private final AiTenderReferenceMapper referenceMapper;

	private final AiTenderReferenceChunkMapper referenceChunkMapper;

	private final AiTenderVisualMapper visualMapper;

	private final RemoteFileService remoteFileService;

	private final AiTenderSourceDocumentParser documentParser;

	private final AiTenderDocxExporter docxExporter;

	private final AiTenderVersionPolicy versionPolicy;

	private final AiTenderAccessContext accessContext;

	private final VisibilitySubjectResolver visibilitySubjectResolver;

	private final ObjectMapper objectMapper;

	private final AiTenderRunExecutor runExecutor;

	private final AiTenderReferenceService referenceService;

	private final AiTenderVisualService visualService;

	@Override
	public IPage<AiTenderProjectVO> page(Page<AiTenderProjectEntity> page, String projectName,
			AiTenderProjectTypeEnum projectType, AiTenderProjectStatusEnum status) {
		IPage<AiTenderProjectEntity> result = projectMapper.selectProjectPage(page, StrUtil.trim(projectName),
				projectType, status, tenantId(), DataScope.of());
		return result.convert(this::toProjectVO);
	}

	@Override
	public AiTenderWorkspaceVO getWorkspace(Long projectId) {
		return workspace(requireInScope(projectId));
	}

	@Override
	public AiTenderSourceVO getSource(Long projectId) {
		requireInScope(projectId);
		return toSourceVO(requireSource(projectId), true);
	}

	@Override
	public AiTenderSectionVO getSection(Long projectId, Long sectionId) {
		requireInScope(projectId);
		AiTenderSectionEntity section = sectionMapper.selectByIdInProject(sectionId, projectId, tenantId());
		if (section == null) {
			throw new AiTenderNotFoundException("标书章节不存在或不属于当前项目");
		}
		return toSectionVO(section, true);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO create(MultipartFile file, String projectName, AiTenderProjectTypeEnum projectType,
			String modelName, Boolean autoIllustration, List<Long> datasetIds, List<MultipartFile> referenceFiles) {
		AiTenderSourceDocumentParser.ParsedDocument parsed = documentParser.parse(file);
		Long projectId = IdUtil.getSnowflakeNextId();
		Long sourceId = IdUtil.getSnowflakeNextId();
		String username = username();
		Long tenantId = tenantId();
		String storageName = StrUtil.format("ai-tender-{}-{}.{}", projectId, sourceId, parsed.extension());
		String uploadedUrl = uploadSource(parsed, storageName);

		AiTenderProjectEntity project = new AiTenderProjectEntity();
		project.setId(projectId);
		project.setProjectName(normalizeProjectName(projectName, parsed.fileName()));
		project.setProjectType(projectType == null ? AiTenderProjectTypeEnum.OTHER : projectType);
		project.setOwnerId(userId());
		project.setDeptId(requireDeptId());
		project.setStatus(AiTenderProjectStatusEnum.UPLOADED);
		project.setModelName(optionalLimited(modelName, MODEL_NAME_MAX_LENGTH, "生成模型名称"));
		project.setAutoIllustration(Boolean.TRUE.equals(autoIllustration));
		project.setSourceVersion(1);
		project.setRequirementsVersion(0);
		project.setOutlineVersion(0);
		project.setDocumentVersion(0);
		project.setProjectVersion(1);
		fillCreateAudit(project, tenantId, username);
		if (projectMapper.insert(project) != 1) {
			throw new AiTenderDataException("AI 投标项目保存失败");
		}

		AiTenderSourceEntity source = new AiTenderSourceEntity();
		source.setId(sourceId);
		source.setProjectId(projectId);
		source.setSourceType(AiTenderSourceTypeEnum.TENDER_DOCUMENT);
		source.setFileName(parsed.fileName());
		source.setStorageName(storageName);
		source.setFileHash(parsed.sha256());
		source.setFileExtension(parsed.extension());
		source.setContentType(parsed.contentType());
		source.setFileSize(parsed.size());
		source.setFileUrl(uploadedUrl);
		source.setParsedContent(parsed.content());
		source.setContentLength(parsed.contentLength());
		fillCreateAudit(source, tenantId, username);
		if (sourceMapper.insert(source) != 1) {
			throw new AiTenderDataException("招标源文件保存失败");
		}
		List<String> referenceWarnings = new ArrayList<>();
		try {
			referenceService.replaceDatasets(projectId, datasetIds, tenantId, username);
		}
		catch (RuntimeException exception) {
			referenceWarnings.add("知识库绑定失败");
			log.warn("AI 投标项目{}创建成功，但知识库引用保存失败", projectId, exception);
		}
		try {
			referenceService.addFiles(projectId, referenceFiles, tenantId, username);
		}
		catch (RuntimeException exception) {
			referenceWarnings.add("部分上传引用资料保存失败");
			log.warn("AI 投标项目{}创建成功，但上传引用资料保存失败", projectId, exception);
		}
		AiTenderWorkspaceVO workspace = workspace(project);
		if (!referenceWarnings.isEmpty()) {
			workspace.setReferenceWarning(StrUtil.join("；", referenceWarnings));
		}
		return workspace;
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO saveReferenceDatasets(Long projectId, AiTenderReferenceDatasetsDTO dto) {
		AiTenderProjectEntity project = requireInScope(projectId);
		referenceService.replaceDatasets(projectId, dto.getDatasetIds(), tenantId(), username());
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO uploadReferenceFiles(Long projectId, List<MultipartFile> files) {
		AiTenderProjectEntity project = requireInScope(projectId);
		referenceService.addFiles(projectId, files, tenantId(), username());
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public void removeReference(Long projectId, Long referenceId) {
		requireInScope(projectId);
		referenceService.remove(projectId, referenceId, tenantId());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO saveSettings(Long projectId, AiTenderSettingsDTO dto) {
		AiTenderProjectEntity project = requireLocked(projectId, requireInScope(projectId).getProjectVersion());
		project.setAutoIllustration(Boolean.TRUE.equals(dto.getAutoIllustration()));
		project.setUpdateBy(username());
		updateProject(project);
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO saveRenderedVisual(Long projectId, Long visualId, MultipartFile file) {
		AiTenderProjectEntity project = requireInScope(projectId);
		visualService.saveRendered(projectId, visualId, file, tenantId(), username());
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public void failRenderedVisual(Long projectId, Long visualId) {
		requireInScope(projectId);
		visualService.failRender(projectId, visualId, tenantId(), username());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO setVisualEnabled(Long projectId, Long visualId, AiTenderVisualStatusDTO dto) {
		AiTenderProjectEntity project = requireInScope(projectId);
		visualService.setEnabled(projectId, visualId, Boolean.TRUE.equals(dto.getEnabled()), tenantId(), username());
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public void removeVisual(Long projectId, Long visualId) {
		requireInScope(projectId);
		visualService.remove(projectId, visualId, tenantId());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO updateRequirements(Long projectId, AiTenderRequirementsSaveDTO dto) {
		AiTenderProjectEntity project = requireLocked(projectId, dto.getProjectVersion());
		AiTenderSourceEntity source = requireSource(projectId);
		itemMapper.logicalDeleteByProject(projectId, tenantId());
		sectionMapper.logicalDeleteByProject(projectId, tenantId());
		int sortOrder = 0;
		for (AiTenderItemSaveDTO item : dto.getItems()) {
			if (!EDITABLE_REQUIREMENT_TYPES.contains(item.getItemType())) {
				throw new AiTenderBadRequestException("手工维护的条目类型仅支持 REQUIREMENT、SCORE、DISQUALIFICATION");
			}
			if (item.getItemType() == AiTenderItemTypeEnum.SCORE && item.getMaxScore() != null
					&& item.getMaxScore().signum() <= 0) {
				throw new AiTenderBadRequestException("评分项最高分必须大于 0");
			}
			if (item.getItemType() != AiTenderItemTypeEnum.SCORE && item.getMaxScore() != null) {
				throw new AiTenderBadRequestException("仅评分项可以填写最高分");
			}
			if (item.getSourceId() != null && !Objects.equals(item.getSourceId(), source.getId())) {
				throw new AiTenderBadRequestException("条目来源文件不属于当前项目");
			}
			AiTenderItemEntity entity = new AiTenderItemEntity();
			entity.setId(IdUtil.getSnowflakeNextId());
			entity.setProjectId(projectId);
			entity.setSourceId(source.getId());
			entity.setItemType(item.getItemType());
			entity.setTitle(StrUtil.trim(item.getTitle()));
			entity.setContent(StrUtil.trim(item.getContent()));
			entity.setMandatory(item.getMandatory());
			entity.setMaxScore(item.getMaxScore());
			entity.setSeverity(item.getSeverity());
			entity.setSourceLocator(StrUtil.trim(item.getSourceLocator()));
			entity.setEvidenceText(StrUtil.trim(item.getEvidenceText()));
			entity.setSortOrder(item.getSortOrder() == null ? sortOrder : item.getSortOrder());
			fillCreateAudit(entity, tenantId(), username());
			if (itemMapper.insert(entity) != 1) {
				throw new AiTenderDataException("招标要求条目保存失败");
			}
			sortOrder++;
		}
		versionPolicy.invalidateFromRequirements(project);
		project.setStatus(AiTenderProjectStatusEnum.REQUIREMENTS_READY);
		project.setErrorMessage(null);
		project.setUpdateBy(username());
		updateProject(project);
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO saveOutline(Long projectId, AiTenderOutlineSaveDTO dto) {
		AiTenderProjectEntity project = requireLocked(projectId, dto.getProjectVersion());
		Map<Long, AiTenderItemEntity> requirementItems = new HashMap<>();
		for (AiTenderItemEntity item : itemMapper.selectByProject(projectId, tenantId())) {
			if (EDITABLE_REQUIREMENT_TYPES.contains(item.getItemType())) {
				requirementItems.put(item.getId(), item);
			}
		}
		if (CollUtil.isEmpty(requirementItems)) {
			throw new AiTenderStateConflictException("请先提取或维护招标要求");
		}
		OutlineCounter counter = new OutlineCounter();
		validateOutline(dto.getSections(), 1, requirementItems, counter);
		sectionMapper.logicalDeleteByProject(projectId, tenantId());
		itemMapper.logicalDeleteByProjectAndTypes(projectId, tenantId(), List.of(AiTenderItemTypeEnum.RISK));
		persistOutlineNodes(projectId, null, dto.getSections(), 1, StrUtil.EMPTY);
		versionPolicy.invalidateFromOutline(project);
		project.setStatus(AiTenderProjectStatusEnum.OUTLINE_READY);
		project.setErrorMessage(null);
		project.setUpdateBy(username());
		updateProject(project);
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderWorkspaceVO saveSection(Long projectId, Long sectionId, AiTenderSectionSaveDTO dto) {
		AiTenderProjectEntity project = requireLocked(projectId, dto.getProjectVersion());
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(projectId, tenantId());
		AiTenderSectionEntity section = sections.stream()
			.filter(candidate -> Objects.equals(candidate.getId(), sectionId))
			.findFirst()
			.orElseThrow(() -> new AiTenderNotFoundException("标书章节不存在或不属于当前项目"));
		if (sections.stream().anyMatch(candidate -> Objects.equals(candidate.getParentId(), sectionId))) {
			throw new AiTenderBadRequestException("仅叶子章节可以保存正文");
		}
		String content = requiredSectionContent(dto.getContentMd());
		section.setContentMd(content);
		section.setWriteStatus(AiTenderWriteStatusEnum.COMPLETED);
		section.setContentVersion(nextVersion(section.getContentVersion()));
		section.setLastRunId(null);
		section.setUpdateBy(username());
		if (sectionMapper.updateById(section) != 1) {
			throw new AiTenderDataException("标书章节正文保存失败");
		}
		itemMapper.logicalDeleteByProjectAndTypes(projectId, tenantId(), List.of(AiTenderItemTypeEnum.RISK));
		versionPolicy.invalidateFromDocument(project);
		project.setStatus(allLeavesWritten(sections, sectionId, content) ? AiTenderProjectStatusEnum.DRAFT_READY
				: AiTenderProjectStatusEnum.OUTLINE_READY);
		project.setErrorMessage(null);
		project.setUpdateBy(username());
		updateProject(project);
		return workspace(project);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiTenderRunVO startRun(Long projectId, AiTenderRunStartDTO dto) {
		if (dto == null || dto.getRunType() == null) {
			throw new AiTenderBadRequestException("运行类型不能为空");
		}
		if (dto.getRunType() != AiTenderRunTypeEnum.WRITE_SECTION && dto.getSectionId() != null) {
			throw new AiTenderBadRequestException("仅单章节撰写可以指定 sectionId");
		}
		if (Boolean.TRUE.equals(dto.getRetry()) && !isWritingRun(dto.getRunType())) {
			throw new AiTenderBadRequestException("仅章节撰写任务支持重试");
		}
		requireInScope(projectId);
		runMapper.lockByProject(projectId, tenantId());
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(projectId, tenantId());
		if (project == null) {
			throw new AiTenderNotFoundException("AI 投标项目不存在或已删除");
		}
		AiTenderSourceEntity source = requireSource(projectId);
		AiTenderSectionEntity targetSection = validateRunPrerequisites(project, dto);
		if (dto.getRunType() == AiTenderRunTypeEnum.OUTLINE || isWritingRun(dto.getRunType())) {
			referenceService.requireSettled(projectId, tenantId());
		}
		if (runMapper.countActive(projectId, tenantId()) > 0) {
			if (!Boolean.TRUE.equals(dto.getRetry()) || !isWritingRun(dto.getRunType())) {
				throw new AiTenderStateConflictException("当前项目已有任务正在执行");
			}
			stopActiveWritingRuns(projectId);
		}
		String modelName = StrUtil.blankToDefault(StrUtil.trim(dto.getModelName()), project.getModelName());
		modelName = optionalLimited(modelName, MODEL_NAME_MAX_LENGTH, "生成模型名称");
		project.setStatus(runningStatus(dto.getRunType()));
		project.setModelName(modelName);
		project.setErrorMessage(null);
		project.setUpdateBy(username());

		AiTenderRunInputSnapshot snapshot = new AiTenderRunInputSnapshot(projectId, dto.getRunType(),
				dto.getSectionId(), versionPolicy.snapshot(project), source.getFileHash(),
				targetSection == null ? null : value(targetSection.getContentVersion()),
				accessContext.user().getRoleIds(), visibilitySubjectResolver.current());
		AiTenderRunEntity run = new AiTenderRunEntity();
		run.setRunId(IdUtil.getSnowflakeNextId());
		run.setProjectId(projectId);
		run.setSectionId(dto.getSectionId());
		run.setRunType(dto.getRunType());
		run.setStatus(AiTenderRunStatusEnum.PENDING);
		run.setProgress(0);
		run.setModelName(modelName);
		run.setInputSnapshotJson(writeJson(snapshot, "运行输入快照"));
		fillCreateAudit(run, tenantId(), username());
		if (runMapper.insert(run) != 1) {
			throw new AiTenderDataException("AI 投标任务保存失败");
		}
		updateProject(project);
		dispatchAfterCommit(run.getRunId(), tenantId());
		return toRunVO(run);
	}

	@Override
	public AiTenderRunVO getRun(Long runId) {
		Long tenantId = tenantId();
		AiTenderRunEntity run = runMapper.selectInTenant(runId, tenantId);
		if (run == null) {
			throw new AiTenderNotFoundException("AI 投标任务不存在");
		}
		requireInScope(run.getProjectId());
		if (run.getStatus() == AiTenderRunStatusEnum.PENDING && olderThan(run.getCreateTime(), PENDING_RETRY_DELAY)) {
			dispatchSafely(run.getRunId(), tenantId);
		}
		else if (run.getStatus() == AiTenderRunStatusEnum.RUNNING
				&& olderThan(run.getStartTime(), staleRunTimeout(run.getRunType()))) {
			runExecutor.failStale(run.getRunId(), tenantId);
			AiTenderRunEntity refreshed = runMapper.selectInTenant(runId, tenantId);
			if (refreshed != null) {
				run = refreshed;
			}
		}
		return toRunVO(run);
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public void remove(Long projectId) {
		requireInScope(projectId);
		runMapper.lockByProject(projectId, tenantId());
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(projectId, tenantId());
		if (project == null || projectMapper.logicalDelete(projectId, tenantId()) != 1) {
			throw new AiTenderNotFoundException("AI 投标项目不存在或已删除");
		}
		// 对象存储中的招标源文件保留，不做物理删除。
		sourceMapper.logicalDeleteByProject(projectId, tenantId());
		itemMapper.logicalDeleteByProject(projectId, tenantId());
		sectionMapper.logicalDeleteByProject(projectId, tenantId());
		runMapper.logicalDeleteByProject(projectId, tenantId());
		referenceChunkMapper.logicalDeleteByProject(projectId, tenantId());
		referenceMapper.logicalDeleteByProject(projectId, tenantId());
		visualMapper.logicalDeleteByProject(projectId, tenantId());
	}

	@Override
	public AiTenderDocumentContent exportDocx(Long projectId) {
		AiTenderProjectEntity project = requireInScope(projectId);
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(projectId, tenantId());
		if (sections.stream().noneMatch(section -> StrUtil.isNotBlank(section.getContentMd()))) {
			throw new AiTenderStateConflictException("当前项目还没有可导出的标书正文");
		}
		List<AiTenderVisualAsset> visualAssets = visualService.listEnabled(projectId, tenantId())
			.stream()
			.map(visual -> downloadVisualAsset(visual))
			.filter(Objects::nonNull)
			.toList();
		byte[] bytes = docxExporter.export(project, sections, visualAssets);
		return new AiTenderDocumentContent(safeExportName(project.getProjectName()) + ".docx", bytes);
	}

	private AiTenderSectionEntity validateRunPrerequisites(AiTenderProjectEntity project, AiTenderRunStartDTO dto) {
		return switch (dto.getRunType()) {
			case INTERPRET -> null;
			case EXTRACT -> {
				if (StrUtil.isBlank(project.getInterpretationContent())) {
					throw new AiTenderStateConflictException("请先完成招标文件解读");
				}
				yield null;
			}
			case OUTLINE -> {
				if (itemMapper.selectByProject(project.getId(), tenantId())
					.stream()
					.noneMatch(item -> EDITABLE_REQUIREMENT_TYPES.contains(item.getItemType()))) {
					throw new AiTenderStateConflictException("请先完成招标要求提取");
				}
				yield null;
			}
			case WRITE_SECTION -> {
				if (dto.getSectionId() == null) {
					throw new AiTenderBadRequestException("单章节撰写必须指定 sectionId");
				}
				AiTenderSectionEntity section = sectionMapper.selectByIdInProject(dto.getSectionId(), project.getId(),
						tenantId());
				if (section == null) {
					throw new AiTenderNotFoundException("标书章节不存在或不属于当前项目");
				}
				if (sectionMapper.selectByProject(project.getId(), tenantId())
					.stream()
					.anyMatch(candidate -> Objects.equals(candidate.getParentId(), section.getId()))) {
					throw new AiTenderBadRequestException("仅叶子章节可以生成正文");
				}
				yield section;
			}
			case WRITE_ALL -> {
				List<AiTenderSectionEntity> leaves = leafSections(project.getId());
				if (CollUtil.isEmpty(leaves)) {
					throw new AiTenderStateConflictException("请先生成或保存标书大纲");
				}
				List<AiTenderSectionEntity> incompleteLeaves = leaves.stream().filter(this::needsWriting).toList();
				if (CollUtil.isEmpty(incompleteLeaves)) {
					throw new AiTenderStateConflictException("所有叶子章节均已完成，无需重复生成");
				}
				if (incompleteLeaves.size() > MAX_WRITE_ALL_SECTIONS) {
					throw new AiTenderBadRequestException("单次生成未完成章节不能超过 " + MAX_WRITE_ALL_SECTIONS + " 个叶子章节");
				}
				yield null;
			}
			case CHECK -> {
				if (leafSections(project.getId()).stream()
					.noneMatch(section -> StrUtil.isNotBlank(section.getContentMd()))) {
					throw new AiTenderStateConflictException("请先撰写标书正文");
				}
				yield null;
			}
		};
	}

	private AiTenderProjectStatusEnum runningStatus(AiTenderRunTypeEnum runType) {
		return switch (runType) {
			case INTERPRET -> AiTenderProjectStatusEnum.INTERPRETING;
			case EXTRACT -> AiTenderProjectStatusEnum.EXTRACTING;
			case OUTLINE -> AiTenderProjectStatusEnum.OUTLINING;
			case WRITE_SECTION, WRITE_ALL -> AiTenderProjectStatusEnum.WRITING;
			case CHECK -> AiTenderProjectStatusEnum.CHECKING;
		};
	}

	private void stopActiveWritingRuns(Long projectId) {
		List<AiTenderRunEntity> activeRuns = runMapper.selectActiveByProjectForUpdate(projectId, tenantId());
		if (CollUtil.isEmpty(activeRuns) || activeRuns.stream().anyMatch(run -> !isWritingRun(run.getRunType()))) {
			throw new AiTenderStateConflictException("当前项目存在非撰写任务，不能按章节重试");
		}
		LocalDateTime endTime = LocalDateTime.now();
		for (AiTenderRunEntity activeRun : activeRuns) {
			activeRun.setStatus(AiTenderRunStatusEnum.FAILED);
			activeRun.setErrorMessage("用户已重新发起专业撰写任务");
			activeRun.setEndTime(endTime);
			activeRun.setDurationMs(activeRun.getStartTime() == null ? 0L
					: Math.max(0L, Duration.between(activeRun.getStartTime(), endTime).toMillis()));
			activeRun.setUpdateBy(username());
			if (runMapper.updateById(activeRun) != 1) {
				throw new AiTenderDataException("原专业撰写任务终止失败");
			}
		}
	}

	private boolean isWritingRun(AiTenderRunTypeEnum runType) {
		return runType == AiTenderRunTypeEnum.WRITE_SECTION || runType == AiTenderRunTypeEnum.WRITE_ALL;
	}

	private boolean needsWriting(AiTenderSectionEntity section) {
		return section.getWriteStatus() != AiTenderWriteStatusEnum.COMPLETED || StrUtil.isBlank(section.getContentMd());
	}

	private void dispatchAfterCommit(Long runId, Long tenantId) {
		Runnable dispatch = () -> dispatchSafely(runId, tenantId);
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			dispatch.run();
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				dispatch.run();
			}
		});
	}

	private void dispatchSafely(Long runId, Long tenantId) {
		try {
			runExecutor.execute(runId, tenantId);
		}
		catch (RuntimeException exception) {
			runExecutor.failDispatch(runId, tenantId, exception);
		}
	}

	private Duration staleRunTimeout(AiTenderRunTypeEnum runType) {
		return runType == AiTenderRunTypeEnum.WRITE_ALL ? WRITE_ALL_STALE_RUN_TIMEOUT : DEFAULT_STALE_RUN_TIMEOUT;
	}

	private boolean olderThan(LocalDateTime time, Duration age) {
		return time == null || time.isBefore(LocalDateTime.now().minus(age));
	}

	private void validateOutline(List<AiTenderOutlineSaveDTO.Node> nodes, int level,
			Map<Long, AiTenderItemEntity> requirementItems, OutlineCounter counter) {
		if (level > MAX_OUTLINE_DEPTH) {
			throw new AiTenderBadRequestException("标书大纲层级不能超过 " + MAX_OUTLINE_DEPTH + " 级");
		}
		for (AiTenderOutlineSaveDTO.Node node : nodes) {
			counter.nodes++;
			if (counter.nodes > MAX_OUTLINE_NODE_COUNT) {
				throw new AiTenderBadRequestException("标书大纲节点不能超过 " + MAX_OUTLINE_NODE_COUNT + " 个");
			}
			List<AiTenderOutlineSaveDTO.Node> children = CollUtil.emptyIfNull(node.getChildren());
			if (CollUtil.isEmpty(children)) {
				if (level < 3) {
					throw new AiTenderBadRequestException("标书大纲至少需要三级，且正文必须位于第三级或更深层级");
				}
				if (!requirementItems.containsKey(node.getSourceItemId())) {
					throw new AiTenderBadRequestException("叶子章节必须关联当前项目的有效需求或评分条目");
				}
				validatePlanJson(node.getPlanJson());
				counter.leaves++;
			}
			else {
				validateOutline(children, level + 1, requirementItems, counter);
			}
		}
		if (level == 1 && counter.leaves == 0) {
			throw new AiTenderBadRequestException("标书大纲必须包含叶子章节");
		}
	}

	private void persistOutlineNodes(Long projectId, Long parentId, List<AiTenderOutlineSaveDTO.Node> nodes, int level,
			String parentNo) {
		for (int index = 0; index < nodes.size(); index++) {
			AiTenderOutlineSaveDTO.Node node = nodes.get(index);
			List<AiTenderOutlineSaveDTO.Node> children = CollUtil.emptyIfNull(node.getChildren());
			String sectionNo = StrUtil.isBlank(parentNo) ? String.valueOf(index + 1) : parentNo + "." + (index + 1);
			AiTenderSectionEntity entity = new AiTenderSectionEntity();
			entity.setId(IdUtil.getSnowflakeNextId());
			entity.setProjectId(projectId);
			entity.setParentId(parentId);
			entity.setSourceItemId(CollUtil.isEmpty(children) ? node.getSourceItemId() : null);
			entity.setSectionNo(sectionNo);
			entity.setTitle(StrUtil.trim(node.getTitle()));
			entity.setSectionType(
					CollUtil.isEmpty(children) ? AiTenderSectionTypeEnum.CONTENT : AiTenderSectionTypeEnum.GROUP);
			entity.setLevel(level);
			entity.setSortOrder(index);
			entity.setPlanJson(StrUtil.trim(node.getPlanJson()));
			entity.setWriteStatus(AiTenderWriteStatusEnum.PENDING);
			entity.setContentVersion(0);
			fillCreateAudit(entity, tenantId(), username());
			if (sectionMapper.insert(entity) != 1) {
				throw new AiTenderDataException("标书大纲保存失败");
			}
			if (CollUtil.isNotEmpty(children)) {
				persistOutlineNodes(projectId, entity.getId(), children, level + 1, sectionNo);
			}
		}
	}

	private void validatePlanJson(String planJson) {
		if (StrUtil.isBlank(planJson)) {
			throw new AiTenderBadRequestException("叶子章节必须包含撰写规划 planJson");
		}
		try {
			JsonNode node = objectMapper.readTree(planJson);
			if (node == null || (!node.isObject() && !node.isArray())) {
				throw new AiTenderBadRequestException("叶子章节 planJson 必须是 JSON 对象或数组");
			}
		}
		catch (JsonProcessingException exception) {
			throw new AiTenderBadRequestException("叶子章节 planJson 不是有效 JSON", exception);
		}
	}

	private AiTenderWorkspaceVO workspace(AiTenderProjectEntity project) {
		AiTenderWorkspaceVO workspace = new AiTenderWorkspaceVO();
		workspace.setProject(toProjectVO(project));
		workspace.setSource(toSourceVO(sourceMapper.selectLatest(project.getId(), tenantId()), false));
		workspace
			.setItems(itemMapper.selectByProject(project.getId(), tenantId()).stream().map(this::toItemVO).toList());
		workspace.setSections(toSectionTree(sectionMapper.selectByProject(project.getId(), tenantId()), false));
		workspace.setLatestRun(toRunVO(runMapper.selectLatest(project.getId(), tenantId())));
		workspace.setReferences(
				referenceService.list(project.getId(), tenantId()).stream().map(this::toReferenceVO).toList());
		workspace
			.setVisuals(visualService.listVisible(project.getId(), tenantId()).stream().map(this::toVisualVO).toList());
		return workspace;
	}

	private List<AiTenderSectionVO> toSectionTree(List<AiTenderSectionEntity> sections, boolean includeContent) {
		Map<Long, AiTenderSectionVO> nodes = new LinkedHashMap<>();
		for (AiTenderSectionEntity section : sections) {
			AiTenderSectionVO node = toSectionVO(section, includeContent);
			node.setChildren(new ArrayList<>());
			nodes.put(section.getId(), node);
		}
		List<AiTenderSectionVO> roots = new ArrayList<>();
		for (AiTenderSectionEntity section : sections) {
			AiTenderSectionVO node = nodes.get(section.getId());
			AiTenderSectionVO parent = nodes.get(section.getParentId());
			if (parent == null) {
				roots.add(node);
			}
			else {
				parent.getChildren().add(node);
			}
		}
		return roots;
	}

	private AiTenderSectionVO toSectionVO(AiTenderSectionEntity section, boolean includeContent) {
		AiTenderSectionVO vo = new AiTenderSectionVO();
		BeanUtil.copyProperties(section, vo);
		if (!includeContent) {
			vo.setContentMd(null);
		}
		return vo;
	}

	private AiTenderProjectVO toProjectVO(AiTenderProjectEntity project) {
		AiTenderProjectVO vo = new AiTenderProjectVO();
		BeanUtil.copyProperties(project, vo);
		return vo;
	}

	private AiTenderSourceVO toSourceVO(AiTenderSourceEntity source, boolean includeContent) {
		if (source == null) {
			return null;
		}
		AiTenderSourceVO vo = new AiTenderSourceVO();
		BeanUtil.copyProperties(source, vo);
		if (!includeContent) {
			vo.setParsedContent(null);
		}
		return vo;
	}

	private String uploadSource(AiTenderSourceDocumentParser.ParsedDocument parsed, String storageName) {
		try {
			R<?> response = remoteFileService.innerUpload(
					new ByteArrayMultipartFile(storageName, parsed.fileName(), parsed.contentType(), parsed.bytes()),
					storageName);
			return uploadedUrl(response);
		}
		catch (AiTenderDataException exception) {
			throw exception;
		}
		catch (RuntimeException exception) {
			throw new AiTenderDataException("招标源文件上传失败", exception);
		}
	}

	private AiTenderItemVO toItemVO(AiTenderItemEntity item) {
		AiTenderItemVO vo = new AiTenderItemVO();
		BeanUtil.copyProperties(item, vo);
		return vo;
	}

	private AiTenderRunVO toRunVO(AiTenderRunEntity run) {
		if (run == null) {
			return null;
		}
		AiTenderRunVO vo = new AiTenderRunVO();
		BeanUtil.copyProperties(run, vo);
		return vo;
	}

	private AiTenderReferenceVO toReferenceVO(com.shiwensoft.frame.aigc.entity.AiTenderReferenceEntity reference) {
		AiTenderReferenceVO vo = new AiTenderReferenceVO();
		BeanUtil.copyProperties(reference, vo);
		return vo;
	}

	private AiTenderVisualVO toVisualVO(com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity visual) {
		AiTenderVisualVO vo = new AiTenderVisualVO();
		BeanUtil.copyProperties(visual, vo);
		return vo;
	}

	private AiTenderProjectEntity requireInScope(Long projectId) {
		AiTenderProjectEntity project = projectMapper.selectInScope(projectId, tenantId(), DataScope.of());
		if (project == null) {
			throw new AiTenderNotFoundException("AI 投标项目不存在或不在当前数据权限范围内");
		}
		return project;
	}

	private AiTenderProjectEntity requireLocked(Long projectId, Integer expectedProjectVersion) {
		requireInScope(projectId);
		AiTenderProjectEntity project = projectMapper.selectCurrentInTenantForUpdate(projectId, tenantId());
		if (project == null) {
			throw new AiTenderNotFoundException("AI 投标项目不存在或已删除");
		}
		if (!Objects.equals(value(project.getProjectVersion()), expectedProjectVersion)) {
			throw new AiTenderStateConflictException("项目内容已更新，请刷新后重试");
		}
		return project;
	}

	private AiTenderSourceEntity requireSource(Long projectId) {
		AiTenderSourceEntity source = sourceMapper.selectLatest(projectId, tenantId());
		if (source == null || StrUtil.isBlank(source.getParsedContent())) {
			throw new AiTenderDataException("招标源文件不存在或解析正文为空");
		}
		return source;
	}

	private List<AiTenderSectionEntity> leafSections(Long projectId) {
		List<AiTenderSectionEntity> sections = sectionMapper.selectByProject(projectId, tenantId());
		Set<Long> parentIds = sections.stream()
			.map(AiTenderSectionEntity::getParentId)
			.filter(Objects::nonNull)
			.collect(java.util.stream.Collectors.toSet());
		return sections.stream().filter(section -> !parentIds.contains(section.getId())).toList();
	}

	private boolean allLeavesWritten(List<AiTenderSectionEntity> sections, Long updatedSectionId, String content) {
		Set<Long> parentIds = sections.stream()
			.map(AiTenderSectionEntity::getParentId)
			.filter(Objects::nonNull)
			.collect(java.util.stream.Collectors.toSet());
		return sections.stream()
			.filter(section -> !parentIds.contains(section.getId()))
			.allMatch(section -> Objects.equals(section.getId(), updatedSectionId) ? StrUtil.isNotBlank(content)
					: StrUtil.isNotBlank(section.getContentMd()));
	}

	private void updateProject(AiTenderProjectEntity project) {
		if (projectMapper.saveWorkflowState(project, tenantId()) != 1) {
			throw new AiTenderDataException("AI 投标项目状态保存失败");
		}
	}

	private String uploadedUrl(R<?> response) {
		if (response == null || !response.isOk() || !(response.getData() instanceof Map<?, ?> data)
				|| !(data.get("url") instanceof String url) || StrUtil.isBlank(url) || url.length() > 1000) {
			throw new AiTenderDataException("招标源文件上传失败");
		}
		return url;
	}

	private String normalizeProjectName(String requested, String fileName) {
		String fallback = FileUtil.mainName(fileName);
		String value = StrUtil.blankToDefault(StrUtil.trim(requested), fallback);
		if (StrUtil.isBlank(value)) {
			value = "未命名投标项目";
		}
		if (value.length() > PROJECT_NAME_MAX_LENGTH) {
			throw new AiTenderBadRequestException("项目名称不能超过 " + PROJECT_NAME_MAX_LENGTH + " 个字符");
		}
		return value;
	}

	private String optionalLimited(String value, int maxLength, String fieldName) {
		String text = StrUtil.trim(value);
		if (StrUtil.isBlank(text)) {
			return null;
		}
		if (text.length() > maxLength) {
			throw new AiTenderBadRequestException(fieldName + "不能超过 " + maxLength + " 个字符");
		}
		return text;
	}

	private String requiredSectionContent(String content) {
		String text = StrUtil.trim(content);
		if (StrUtil.isBlank(text)) {
			throw new AiTenderBadRequestException("章节正文不能为空");
		}
		if (text.length() > MAX_SECTION_CONTENT_CHARS) {
			throw new AiTenderBadRequestException("章节正文不能超过 " + MAX_SECTION_CONTENT_CHARS + " 个字符");
		}
		return text;
	}

	private String writeJson(Object value, String name) {
		try {
			return objectMapper.writeValueAsString(value);
		}
		catch (JsonProcessingException exception) {
			throw new AiTenderDataException(name + "序列化失败", exception);
		}
	}

	private String safeExportName(String projectName) {
		String safe = StrUtil
			.trim(StrUtil.blankToDefault(projectName, "AI投标文件").replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_"));
		return StrUtil.isBlank(safe) ? "AI投标文件" : safe;
	}

	private AiTenderVisualAsset downloadVisualAsset(com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity visual) {
		try (Response response = remoteFileService.getFile(visual.getImageUrl())) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw new AiTenderDataException("信息图文件读取失败");
			}
			try (InputStream inputStream = response.body().asInputStream()) {
				return new AiTenderVisualAsset(visual.getSectionId(), visualCaption(visual), visual.getAnchorText(),
						inputStream.readAllBytes());
			}
		}
		catch (IOException | RuntimeException exception) {
			log.warn("AI 投标信息图{}下载失败，Word 导出将跳过该图", visual.getId(), exception);
			return null;
		}
	}

	private String visualCaption(com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity visual) {
		AiTenderSectionEntity section = sectionMapper.selectByIdInProject(visual.getSectionId(), visual.getProjectId(),
				tenantId());
		String sectionNo = section == null ? null : section.getSectionNo();
		String prefix = StrUtil.isBlank(sectionNo) ? "图" : "图 " + StrUtil.replace(sectionNo, ".", "-");
		return prefix + StrUtil.SPACE + StrUtil.blankToDefault(visual.getTitle(), "信息图");
	}

	private void fillCreateAudit(AiTenderProjectEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private void fillCreateAudit(AiTenderSourceEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private void fillCreateAudit(AiTenderItemEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private void fillCreateAudit(AiTenderSectionEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private void fillCreateAudit(AiTenderRunEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private Long tenantId() {
		Long tenantId = accessContext.user().getTenantId();
		if (tenantId == null) {
			throw new AiTenderDataException("当前请求缺少租户上下文");
		}
		return tenantId;
	}

	private Long userId() {
		return accessContext.user().getId();
	}

	private Long requireDeptId() {
		Long deptId = accessContext.user().getDeptId();
		if (deptId == null) {
			throw new AiTenderDataException("当前用户未配置主部门，无法创建 AI 投标项目");
		}
		return deptId;
	}

	private String username() {
		return accessContext.user().getUsername();
	}

	private int nextVersion(Integer version) {
		return Math.incrementExact(value(version));
	}

	private int value(Integer version) {
		return version == null ? 0 : version;
	}

	private static final class OutlineCounter {

		private int nodes;

		private int leaves;

	}

}
