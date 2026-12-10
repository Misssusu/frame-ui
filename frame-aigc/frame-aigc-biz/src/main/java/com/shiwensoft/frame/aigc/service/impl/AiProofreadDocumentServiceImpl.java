package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.constant.ProofreadHandleStatusEnum;
import com.shiwensoft.frame.aigc.constant.ProofreadJobStatusEnum;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentCreateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentImportResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadLatestJobResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadOriginalFile;
import com.shiwensoft.frame.aigc.dto.AiProofreadResultStateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkspaceResponse;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobEntity;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobResultEntity;
import com.shiwensoft.frame.aigc.entity.AiProofreadDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiProofreadDocumentMapper;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckJobResultService;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckJobService;
import com.shiwensoft.frame.aigc.service.AiProofreadDocumentService;
import com.shiwensoft.frame.aigc.service.DocumentConversionService;
import com.shiwensoft.frame.aigc.support.proofread.PreparedProofreadContent;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorService;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorStatus;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import feign.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * AI 审校文档工作区实现。
 */
@Service
@RequiredArgsConstructor
public class AiProofreadDocumentServiceImpl extends ServiceImpl<AiProofreadDocumentMapper, AiProofreadDocumentEntity>
		implements AiProofreadDocumentService {

	private static final Set<String> WORD_EXTENSIONS = Set.of("doc", "docx");

	private static final long RUNNING_JOB_TIMEOUT_HOURS = 2;

	private static final String RUNNING_JOB_TIMEOUT_ERROR = "审校任务执行超时，已自动结束";

	private final RemoteFileService remoteFileService;

	private final DocumentConversionService documentConversionService;

	private final AiProofreadCheckJobService jobService;

	private final AiProofreadCheckJobResultService resultService;

	private final ProofreadAnchorService proofreadAnchorService;

	@Override
	public AiProofreadDocumentImportResponse importDocument(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new CheckedException("文件为空");
		}
		String originalFilename = file.getOriginalFilename();
		String fileName = StrUtil.blankToDefault(
				StrUtil.isBlank(originalFilename) ? null : FileUtil.getName(originalFilename), "未命名文档.docx");
		String extension = FileUtil.extName(fileName).toLowerCase(Locale.ROOT);
		if (!WORD_EXTENSIONS.contains(extension)) {
			throw new CheckedException("仅支持 doc、docx 文件");
		}
		String html;
		try (InputStream inputStream = file.getInputStream()) {
			html = documentConversionService.wordToHtml(inputStream);
		}
		catch (IOException exception) {
			throw new CheckedException("读取 Word 文件失败");
		}
		if (StrUtil.isBlank(html)) {
			throw new CheckedException("Word 文档内容为空");
		}
		PreparedProofreadContent preparedContent = proofreadAnchorService.prepare(html);
		html = preparedContent.normalizedHtml();

		Long documentId = IdWorker.getId();
		String storageName = StrUtil.format("proofread-{}.{}", documentId, extension);
		R<?> uploadResponse = remoteFileService.innerUpload(file, storageName);
		String originalFileUrl = extractUploadedUrl(uploadResponse);

		AiProofreadDocumentEntity document = new AiProofreadDocumentEntity();
		document.setId(documentId);
		document.setFileName(fileName);
		document.setOriginalFileUrl(originalFileUrl);
		document.setOriginalContentType(StrUtil.blankToDefault(file.getContentType(), MediaType.APPLICATION_OCTET_STREAM_VALUE));
		document.setOriginalHtml(html);
		document.setWorkingHtml(html);
		if (!this.save(document)) {
			throw new CheckedException("保存审校文档失败");
		}
		return new AiProofreadDocumentImportResponse(documentId, fileName, html);
	}

	@Override
	public AiProofreadDocumentImportResponse createDocument(AiProofreadDocumentCreateRequest request) {
		if (request == null || StrUtil.isBlank(request.getHtmlContent())) {
			throw new CheckedException("待校对内容不能为空");
		}
		PreparedProofreadContent preparedContent = proofreadAnchorService.prepare(request.getHtmlContent());
		String normalizedHtml = preparedContent.normalizedHtml();
		if (StrUtil.isBlank(normalizedHtml)) {
			throw new CheckedException("待校对内容不能为空");
		}
		AiProofreadDocumentEntity document = new AiProofreadDocumentEntity();
		document.setId(IdWorker.getId());
		document.setFileName(StrUtil.blankToDefault(StrUtil.trim(request.getFileName()), "未命名文档"));
		document.setOriginalFileUrl(StrUtil.EMPTY);
		document.setOriginalContentType(MediaType.TEXT_HTML_VALUE);
		document.setOriginalHtml(normalizedHtml);
		document.setWorkingHtml(normalizedHtml);
		if (!this.save(document)) {
			throw new CheckedException("创建审校文档失败");
		}
		return new AiProofreadDocumentImportResponse(document.getId(), document.getFileName(), normalizedHtml);
	}

	@Override
	public AiProofreadWorkspaceResponse getWorkspace(Long documentId) {
		AiProofreadDocumentEntity document = requireOwnedDocument(documentId);
		recoverStaleJobs(documentId, document.getCreateBy());
		AiProofreadCheckJobEntity latestJob = latestJob(documentId, document.getCreateBy());
		AiProofreadCheckJobEntity displayJob = jobService.lambdaQuery()
				.eq(AiProofreadCheckJobEntity::getDocumentId, documentId)
				.eq(AiProofreadCheckJobEntity::getCreateBy, document.getCreateBy())
				.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.COMPLETED.getCode())
				.orderByDesc(AiProofreadCheckJobEntity::getRoundNo)
				.orderByDesc(AiProofreadCheckJobEntity::getId)
				.last("limit 1")
				.one();
		AiProofreadLatestJobResponse latestJobResponse = latestJob == null ? null : new AiProofreadLatestJobResponse(
				latestJob.getId(), latestJob.getJobStatus(), latestJob.getRoundNo(), latestJob.getFinishTime(),
				latestJob.getError(), latestJob.getProcessInfo());
		return new AiProofreadWorkspaceResponse(document.getId(), document.getFileName(), document.getWorkingHtml(),
				StrUtil.isNotBlank(document.getOriginalFileUrl()),
					latestJobResponse, displayJob == null ? null : displayJob.getId());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiProofreadWorkingStateResponse saveWorkingState(Long documentId, AiProofreadWorkingStateRequest request) {
		AiProofreadDocumentEntity document = requireOwnedDocumentForUpdate(documentId);
		if (request == null || request.getHtmlContent() == null) {
			throw new CheckedException("工作副本内容不能为空");
		}
		assertNoRunningJob(documentId, document.getCreateBy());
		PreparedProofreadContent preparedContent = proofreadAnchorService.prepare(request.getHtmlContent());
		List<AiProofreadResultStateRequest> stateRequests = request.getResultStates() == null
					? List.of() : request.getResultStates();
		if (CollUtil.isNotEmpty(stateRequests)) {
			updateResultStates(documentId, request.getCurrentJobId(), stateRequests, preparedContent);
		}
		document.setWorkingHtml(preparedContent.normalizedHtml());
		if (!this.updateById(document)) {
			throw new CheckedException("保存工作副本失败");
		}
		return new AiProofreadWorkingStateResponse(document.getWorkingHtml(), LocalDateTime.now());
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiProofreadRoundResponse startRound(Long documentId, AiProofreadRoundRequest request) {
		AiProofreadDocumentEntity document = requireOwnedDocumentForUpdate(documentId);
		if (request == null || CollUtil.isEmpty(request.getDimensions())) {
			throw new CheckedException("请至少选择一个校对维度");
		}
		if (StrUtil.isBlank(document.getWorkingHtml())) {
			throw new CheckedException("待校对内容不能为空");
		}
		assertNoRunningJob(documentId, document.getCreateBy());
		AiProofreadCheckJobEntity latestJob = latestJob(documentId, document.getCreateBy());
		int roundNo = latestJob == null || latestJob.getRoundNo() == null ? 1 : latestJob.getRoundNo() + 1;
		Long jobId = jobService.startProofreadRound(documentId, roundNo, document.getFileName(),
				document.getWorkingHtml(), request.getDimensions());
		return new AiProofreadRoundResponse(jobId, roundNo);
	}

	@Override
	public AiProofreadOriginalFile getOriginalFile(Long documentId) {
		AiProofreadDocumentEntity document = requireOwnedDocument(documentId);
		if (StrUtil.isBlank(document.getOriginalFileUrl())) {
			throw new CheckedException("原始文件不存在");
		}
		try (Response response = remoteFileService.getFile(document.getOriginalFileUrl())) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw new CheckedException("原始文件读取失败");
			}
			try (InputStream inputStream = response.body().asInputStream()) {
				return new AiProofreadOriginalFile(document.getFileName(),
						StrUtil.blankToDefault(document.getOriginalContentType(), MediaType.APPLICATION_OCTET_STREAM_VALUE),
						inputStream.readAllBytes());
			}
		}
		catch (IOException exception) {
			throw new CheckedException("原始文件读取失败");
		}
	}

	@Override
	public AiProofreadDocumentEntity getOwnedDocument(Long documentId) {
		if (documentId == null) {
			return null;
		}
		FrameUser user = SecurityUtils.getUser();
		if (user == null || StrUtil.isBlank(user.getUsername())) {
			return null;
		}
		return this.lambdaQuery()
				.eq(AiProofreadDocumentEntity::getId, documentId)
				.eq(AiProofreadDocumentEntity::getCreateBy, user.getUsername())
				.one();
	}

	private AiProofreadDocumentEntity requireOwnedDocument(Long documentId) {
		AiProofreadDocumentEntity document = getOwnedDocument(documentId);
		if (document == null) {
			throw new CheckedException("文档不存在或无权访问");
		}
		return document;
	}

	private AiProofreadDocumentEntity requireOwnedDocumentForUpdate(Long documentId) {
		if (documentId == null) {
			throw new CheckedException("文档不存在或无权访问");
		}
		FrameUser user = SecurityUtils.getUser();
		if (user == null || StrUtil.isBlank(user.getUsername())) {
			throw new CheckedException("文档不存在或无权访问");
		}
		AiProofreadDocumentEntity document = this.lambdaQuery()
				.eq(AiProofreadDocumentEntity::getId, documentId)
				.eq(AiProofreadDocumentEntity::getCreateBy, user.getUsername())
				.last("for update")
				.one();
		if (document == null) {
			throw new CheckedException("文档不存在或无权访问");
		}
		return document;
	}

	private AiProofreadCheckJobEntity latestJob(Long documentId, String owner) {
		return jobService.lambdaQuery()
				.eq(AiProofreadCheckJobEntity::getDocumentId, documentId)
				.eq(AiProofreadCheckJobEntity::getCreateBy, owner)
				.orderByDesc(AiProofreadCheckJobEntity::getRoundNo)
				.orderByDesc(AiProofreadCheckJobEntity::getId)
				.last("limit 1")
				.one();
	}

	private void assertNoRunningJob(Long documentId, String owner) {
		recoverStaleJobs(documentId, owner);
		long runningCount = jobService.lambdaQuery()
				.eq(AiProofreadCheckJobEntity::getDocumentId, documentId)
				.eq(AiProofreadCheckJobEntity::getCreateBy, owner)
				.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.IN_PROGRESS.getCode())
				.count();
		if (runningCount > 0) {
			throw new CheckedException("审校任务运行中，暂不能编辑或创建新轮次");
		}
	}

	private void recoverStaleJobs(Long documentId, String owner) {
		LocalDateTime cutoff = LocalDateTime.now().minusHours(RUNNING_JOB_TIMEOUT_HOURS);
		jobService.lambdaUpdate()
				.eq(AiProofreadCheckJobEntity::getDocumentId, documentId)
				.eq(AiProofreadCheckJobEntity::getCreateBy, owner)
				.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.IN_PROGRESS.getCode())
				.and(stale -> stale.lt(AiProofreadCheckJobEntity::getUpdateTime, cutoff)
						.or(missingUpdate -> missingUpdate.isNull(AiProofreadCheckJobEntity::getUpdateTime)
								.lt(AiProofreadCheckJobEntity::getCreateTime, cutoff)))
				.set(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.FAILED.getCode())
				.set(AiProofreadCheckJobEntity::getFinishTime, LocalDateTime.now())
				.set(AiProofreadCheckJobEntity::getError, RUNNING_JOB_TIMEOUT_ERROR)
				.set(AiProofreadCheckJobEntity::getProcessInfo, null)
				.update();
	}

	private void updateResultStates(Long documentId, Long currentJobId,
			List<AiProofreadResultStateRequest> stateRequests, PreparedProofreadContent preparedContent) {
		if (currentJobId == null) {
			throw new CheckedException("缺少当前审校轮次 ID");
		}
		AiProofreadCheckJobEntity job = jobService.getOwnedJob(currentJobId);
		if (job == null || !documentId.equals(job.getDocumentId())) {
			throw new CheckedException("审校轮次不存在或不属于当前文档");
		}

		Set<Long> resultIds = new HashSet<>();
		Map<Long, AiProofreadResultStateRequest> stateById = new java.util.LinkedHashMap<>();
		for (AiProofreadResultStateRequest stateRequest : stateRequests) {
			if (stateRequest == null || stateRequest.getResultId() == null || !resultIds.add(stateRequest.getResultId())) {
				throw new CheckedException("审校命中状态包含无效或重复 ID");
			}
			String rawStatus = StrUtil.trim(stateRequest.getHandleStatus());
			if (StrUtil.isBlank(rawStatus)) {
				throw new CheckedException("审校命中处理状态不能为空");
			}
			String handleStatus = rawStatus.toUpperCase(Locale.ROOT);
			if (!ProofreadHandleStatusEnum.supports(handleStatus)) {
				throw new CheckedException("不支持的审校命中处理状态");
			}
			Integer startOffset = stateRequest.getStartOffset();
			Integer endOffset = stateRequest.getEndOffset();
			if ((startOffset == null) != (endOffset == null)
					|| (startOffset != null && (startOffset < 0 || startOffset >= endOffset))) {
				throw new CheckedException("审校命中偏移无效");
			}
			stateRequest.setHandleStatus(handleStatus);
			stateById.put(stateRequest.getResultId(), stateRequest);
		}

		List<AiProofreadCheckJobResultEntity> existingResults = resultService.lambdaQuery()
				.in(AiProofreadCheckJobResultEntity::getId, resultIds)
				.eq(AiProofreadCheckJobResultEntity::getJobId, currentJobId)
				.list();
		if (existingResults.size() != resultIds.size()) {
			throw new CheckedException("部分审校命中不存在或不属于当前轮次");
		}

		LocalDateTime now = LocalDateTime.now();
		List<AiProofreadCheckJobResultEntity> updates = new ArrayList<>(existingResults.size());
		for (AiProofreadCheckJobResultEntity existing : existingResults) {
			AiProofreadResultStateRequest state = stateById.get(existing.getId());
			String status = state.getHandleStatus();
			AiProofreadCheckJobResultEntity update = new AiProofreadCheckJobResultEntity();
			update.setId(existing.getId());
			update.setHandleStatus(status);
			if (ProofreadHandleStatusEnum.PENDING.getCode().equals(status) && state.getStartOffset() != null) {
				var resolution = proofreadAnchorService.resolve(preparedContent, existing.getBlockId(),
						existing.getIssueText(), existing.getContextBefore(), existing.getContextAfter());
				if (resolution.status() != ProofreadAnchorStatus.LOCATED
						|| !state.getStartOffset().equals(resolution.startOffset())
						|| !state.getEndOffset().equals(resolution.endOffset())) {
					throw new CheckedException("审校命中偏移已失效，请刷新后重试");
				}
				update.setStartOffset(resolution.startOffset());
				update.setEndOffset(resolution.endOffset());
				update.setAnchorStatus(ProofreadAnchorStatus.LOCATED.name());
			}
			update.setHandledTime(ProofreadHandleStatusEnum.PENDING.getCode().equals(status) ? null : now);
			updates.add(update);
		}
		if (!resultService.updateBatchById(updates)) {
			throw new CheckedException("保存审校命中状态失败");
		}
	}

	private String extractUploadedUrl(R<?> response) {
		if (response == null || !response.isOk() || !(response.getData() instanceof Map<?, ?> data)
				|| !(data.get("url") instanceof String url) || StrUtil.isBlank(url)) {
			throw new CheckedException("原始文件上传失败");
		}
		return url;
	}
}
