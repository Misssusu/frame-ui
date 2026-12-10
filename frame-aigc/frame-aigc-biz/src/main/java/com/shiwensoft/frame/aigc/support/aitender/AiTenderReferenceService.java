package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderReferenceChunkEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderReferenceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceTypeEnum;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceChunkMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceMapper;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderStateConflictException;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AI 标书引用资料边界。
 * <p>
 * 知识库沿用现有实时召回；项目上传文件使用项目隔离切片。召回结果只作为本次模型输入返回，不持久化。
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AiTenderReferenceService {

	private static final int MAX_FILE_COUNT = 20;

	private static final long MAX_PROJECT_FILE_BYTES = 500L * 1024 * 1024;

	private static final int MAX_RECALL_CHUNKS = 12;

	private static final int MAX_CHUNKS_PER_SOURCE = 4;

	private static final int MAX_QUERY_CHARS = 8_000;

	private final AiTenderReferenceMapper referenceMapper;

	private final AiTenderReferenceChunkMapper chunkMapper;

	private final AiDatasetMapper datasetMapper;

	private final AiSliceService sliceService;

	private final RemoteFileService remoteFileService;

	private final AiTenderSourceDocumentParser documentParser;

	private final AiTenderReferenceExecutor referenceExecutor;

	private final ObjectMapper objectMapper;

	/**
	 * 查询项目引用资料。
	 */
	public List<AiTenderReferenceEntity> list(Long projectId, Long tenantId) {
		return referenceMapper.selectByProject(projectId, tenantId);
	}

	/**
	 * 覆盖项目选择的知识库。
	 */
	public void replaceDatasets(Long projectId, List<Long> datasetIds, Long tenantId, String username) {
		List<Long> normalized = CollUtil.emptyIfNull(datasetIds)
			.stream()
			.filter(java.util.Objects::nonNull)
			.distinct()
			.toList();
		if (normalized.size() > MAX_FILE_COUNT) {
			throw new AiTenderBadRequestException("单个项目最多选择 20 个知识库");
		}
		Map<Long, AiDatasetEntity> datasets = normalized.isEmpty() ? Map.of()
				: datasetMapper.selectBatchIds(normalized)
					.stream()
					.collect(Collectors.toMap(AiDatasetEntity::getId, Function.identity()));
		if (datasets.size() != normalized.size()) {
			throw new AiTenderBadRequestException("选择的知识库不存在");
		}
		referenceMapper.logicalDeleteDatasets(projectId, tenantId);
		for (Long datasetId : normalized) {
			AiDatasetEntity dataset = datasets.get(datasetId);
			AiTenderReferenceEntity reference = new AiTenderReferenceEntity();
			reference.setId(IdUtil.getSnowflakeNextId());
			reference.setProjectId(projectId);
			reference.setReferenceType(AiTenderReferenceTypeEnum.DATASET);
			reference.setDatasetId(dataset.getId());
			reference.setDatasetName(StrUtil.subWithLength(dataset.getName(), 0, 255));
			reference.setStatus(AiTenderReferenceStatusEnum.READY);
			fillAudit(reference, tenantId, username);
			if (referenceMapper.insert(reference) != 1) {
				throw new AiTenderDataException("知识库引用保存失败");
			}
		}
	}

	/**
	 * 保存项目引用文件并在事务提交后异步解析。
	 */
	public void addFiles(Long projectId, List<MultipartFile> files, Long tenantId, String username) {
		List<MultipartFile> safeFiles = CollUtil.emptyIfNull(files)
			.stream()
			.filter(java.util.Objects::nonNull)
			.toList();
		if (safeFiles.isEmpty()) {
			return;
		}
		long existingCount = referenceMapper.countFiles(projectId, tenantId);
		if (existingCount + safeFiles.size() > MAX_FILE_COUNT) {
			throw new AiTenderBadRequestException("单个项目最多上传 20 份引用资料");
		}
		long addedBytes = safeFiles.stream().mapToLong(MultipartFile::getSize).sum();
		long existingBytes = java.util.Objects.requireNonNullElse(referenceMapper.sumFileSize(projectId, tenantId), 0L);
		if (existingBytes + addedBytes > MAX_PROJECT_FILE_BYTES) {
			throw new AiTenderBadRequestException("单个项目引用资料总大小不能超过 500 MB");
		}
		for (MultipartFile file : safeFiles) {
			saveFile(projectId, file, tenantId, username);
		}
	}

	/**
	 * 删除一项引用资料，只清理业务元数据与切片，不删除对象存储文件。
	 */
	public void remove(Long projectId, Long referenceId, Long tenantId) {
		AiTenderReferenceEntity reference = referenceMapper.selectByIdInProject(referenceId, projectId, tenantId);
		if (reference == null) {
			throw new AiTenderNotFoundException("引用资料不存在或不属于当前项目");
		}
		chunkMapper.logicalDeleteByReference(referenceId, tenantId);
		if (referenceMapper.logicalDelete(referenceId, projectId, tenantId) != 1) {
			throw new AiTenderNotFoundException("引用资料不存在或已删除");
		}
	}

	/**
	 * 检查所有仍在处理的资料。失败资料不阻塞，也不会进入模型输入。
	 */
	public void requireSettled(Long projectId, Long tenantId) {
		if (referenceMapper.countByStatus(projectId, tenantId, AiTenderReferenceStatusEnum.PARSING) > 0) {
			throw new AiTenderStateConflictException("引用资料正在解析，请等待全部所选资料处理完成");
		}
	}

	/**
	 * 使用历史角色快照召回生成任务的引用资料；知识库仍须满足匿名访问条件。
	 * @param projectId 标书项目 ID
	 * @param query 查询内容；空白时返回空串
	 * @param tenantId 项目租户 ID
	 * @param roleIds 角色快照；null 按空列表处理
	 * @return 格式化引用内容；无可用资料时为空串
	 */
	public String recall(Long projectId, String query, Long tenantId, Collection<Long> roleIds) {
		return recall(projectId, query, tenantId, roleIds, null);
	}

	/**
	 * 使用完整身份快照召回生成任务的引用资料，知识库召回同时校验两层范围。
	 * @param projectId 标书项目 ID
	 * @param query 查询内容；空白时返回空串
	 * @param tenantId 项目租户 ID
	 * @param roleIds 历史角色快照；null 按空列表处理
	 * @param subject 可信身份快照；null 回退到历史角色快照路径
	 * @return 格式化引用内容；无可用资料时为空串
	 */
	public String recall(Long projectId, String query, Long tenantId, Collection<Long> roleIds,
			VisibilitySubject subject) {
		String boundedQuery = StrUtil.subWithLength(StrUtil.trim(query), 0, MAX_QUERY_CHARS);
		if (StrUtil.isBlank(boundedQuery)) {
			return StrUtil.EMPTY;
		}
		List<AiTenderReferenceEntity> references = list(projectId, tenantId).stream()
			.filter(reference -> reference.getStatus() == AiTenderReferenceStatusEnum.READY)
			.toList();
		if (references.isEmpty()) {
			return StrUtil.EMPTY;
		}
		Map<Long, AiTenderReferenceEntity> files = new HashMap<>();
		references.stream()
			.filter(reference -> reference.getReferenceType() == AiTenderReferenceTypeEnum.FILE)
			.forEach(reference -> files.put(reference.getId(), reference));
		List<RecallCandidate> candidates = new ArrayList<>();
		for (AiTenderReferenceChunkEntity chunk : chunkMapper.selectReadyByProject(projectId, tenantId)) {
			AiTenderReferenceEntity reference = files.get(chunk.getReferenceId());
			if (reference != null) {
				candidates.add(new RecallCandidate("FILE:" + reference.getId(), "项目上传资料", reference.getFileName(),
						chunk.getContent(), lexicalScore(boundedQuery, chunk.getContent())));
			}
		}
		for (AiTenderReferenceEntity reference : references) {
			if (reference.getReferenceType() == AiTenderReferenceTypeEnum.DATASET) {
				candidates.addAll(recallDataset(reference, boundedQuery, roleIds, subject));
			}
		}
		return format(selectCandidates(candidates));
	}

	private void saveFile(Long projectId, MultipartFile file, Long tenantId, String username) {
		String extension = documentParser.validateMetadata(file.getOriginalFilename(), file.getSize());
		byte[] bytes;
		try {
			bytes = file.getBytes();
		}
		catch (IOException exception) {
			throw new AiTenderBadRequestException("引用资料读取失败", exception);
		}
		Long referenceId = IdUtil.getSnowflakeNextId();
		String originalName = FileUtil.getName(StrUtil.blankToDefault(file.getOriginalFilename(), "引用资料." + extension));
		String storageName = StrUtil.format("ai-tender-reference-{}-{}.{}", projectId, referenceId, extension);
		String fileUrl;
		try {
			R<?> response = remoteFileService.innerUpload(
					new ByteArrayMultipartFile(storageName, originalName, file.getContentType(), bytes), storageName);
			fileUrl = uploadedUrl(response);
		}
		catch (RuntimeException exception) {
			throw new AiTenderDataException("引用资料上传失败", exception);
		}
		AiTenderReferenceEntity reference = new AiTenderReferenceEntity();
		reference.setId(referenceId);
		reference.setProjectId(projectId);
		reference.setReferenceType(AiTenderReferenceTypeEnum.FILE);
		reference.setFileName(originalName);
		reference.setStorageName(storageName);
		reference.setFileUrl(fileUrl);
		reference.setFileHash(sha256(bytes));
		reference.setFileExtension(extension);
		reference.setContentType(StrUtil.blankToDefault(file.getContentType(), "application/octet-stream"));
		reference.setFileSize((long) bytes.length);
		reference.setStatus(AiTenderReferenceStatusEnum.PARSING);
		fillAudit(reference, tenantId, username);
		if (referenceMapper.insert(reference) != 1) {
			throw new AiTenderDataException("引用资料保存失败");
		}
		dispatchAfterCommit(referenceId, tenantId, username);
	}

	private List<RecallCandidate> recallDataset(AiTenderReferenceEntity reference, String query,
			Collection<Long> roleIds, VisibilitySubject subject) {
		AiSliceReCallRequestDTO request = new AiSliceReCallRequestDTO();
		request.setDatasetId(reference.getDatasetId());
		request.setContent(query);
		request.setTopK(MAX_RECALL_CHUNKS);
		request.setFullTextSearch(YesNoEnum.YES.getCode());
		request.setReRanking(YesNoEnum.YES.getCode());
		request.setRoleIds(roleIds == null ? List.of() : List.copyOf(roleIds));
		request.setVisibilitySubject(subject);
		try {
			return sliceService.recall(request)
				.stream()
				.filter(item -> StrUtil.isNotBlank(item.getContent()))
				.map(item -> new RecallCandidate(datasetSourceKey(reference, item), "知识库资料",
						StrUtil.blankToDefault(reference.getDatasetName(), String.valueOf(reference.getDatasetId())),
						item.getContent(), score(item.getScore())))
				.toList();
		}
		catch (RuntimeException exception) {
			log.warn("AI 标书知识库召回失败，datasetId={}", reference.getDatasetId(), exception);
			return List.of();
		}
	}

	private String datasetSourceKey(AiTenderReferenceEntity reference, AiSliceReCallDTO item) {
		String fallback = "DATASET:" + reference.getDatasetId();
		if (StrUtil.isBlank(item.getMetadata())) {
			return fallback;
		}
		try {
			JsonNode metadata = objectMapper.readTree(item.getMetadata());
			JsonNode documentId = metadata.path("documentId");
			if (documentId.isMissingNode()) {
				documentId = metadata.path("document_id");
			}
			return documentId.isMissingNode() || documentId.isNull() ? fallback
					: "DATASET:" + reference.getDatasetId() + ":DOC:" + documentId.asText();
		}
		catch (Exception ignored) {
			return fallback;
		}
	}

	private List<RecallCandidate> selectCandidates(List<RecallCandidate> candidates) {
		List<RecallCandidate> sorted = candidates.stream()
			.filter(candidate -> StrUtil.isNotBlank(candidate.content()))
			.sorted(Comparator.comparingDouble(RecallCandidate::score).reversed())
			.toList();
		Map<String, Integer> sourceCounts = new HashMap<>();
		List<RecallCandidate> selected = new ArrayList<>();
		for (RecallCandidate candidate : sorted) {
			if (selected.size() >= MAX_RECALL_CHUNKS) {
				break;
			}
			int count = sourceCounts.getOrDefault(candidate.sourceKey(), 0);
			if (count >= MAX_CHUNKS_PER_SOURCE) {
				continue;
			}
			selected.add(candidate);
			sourceCounts.put(candidate.sourceKey(), count + 1);
		}
		return selected;
	}

	private String format(List<RecallCandidate> candidates) {
		if (candidates.isEmpty()) {
			return StrUtil.EMPTY;
		}
		StringBuilder result = new StringBuilder();
		for (int index = 0; index < candidates.size(); index++) {
			RecallCandidate candidate = candidates.get(index);
			result.append("【引用资料 ")
				.append(index + 1)
				.append("｜")
				.append(candidate.sourceType())
				.append("｜")
				.append(candidate.sourceName())
				.append("】\n")
				.append(candidate.content())
				.append("\n\n");
		}
		return StrUtil.trim(result);
	}

	private double lexicalScore(String query, String content) {
		String normalizedContent = StrUtil.nullToEmpty(content).toLowerCase(Locale.ROOT);
		Set<String> terms = new LinkedHashSet<>();
		for (String term : query.toLowerCase(Locale.ROOT).split("[\\p{Punct}\\p{IsPunctuation}\\s]+")) {
			if (term.length() >= 2) {
				terms.add(term);
			}
		}
		if (terms.isEmpty()) {
			return 0D;
		}
		long hits = terms.stream().filter(normalizedContent::contains).count();
		return (double) hits / terms.size();
	}

	private double score(String value) {
		try {
			return Double.parseDouble(StrUtil.blankToDefault(value, "0"));
		}
		catch (NumberFormatException ignored) {
			return 0D;
		}
	}

	private void dispatchAfterCommit(Long referenceId, Long tenantId, String username) {
		Runnable dispatch = () -> referenceExecutor.execute(referenceId, tenantId, username);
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

	private String uploadedUrl(R<?> response) {
		if (response == null || !response.isOk() || !(response.getData() instanceof Map<?, ?> data)
				|| !(data.get("url") instanceof String url) || StrUtil.isBlank(url) || url.length() > 1000) {
			throw new AiTenderDataException("引用资料上传失败");
		}
		return url;
	}

	private String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("当前运行环境不支持 SHA-256", exception);
		}
	}

	private void fillAudit(AiTenderReferenceEntity entity, Long tenantId, String username) {
		entity.setTenantId(tenantId);
		entity.setCreateBy(username);
		entity.setUpdateBy(username);
		entity.setDelFlag(CommonConstants.STATUS_NORMAL);
	}

	private record RecallCandidate(String sourceKey, String sourceType, String sourceName, String content,
			double score) {
	}

}
