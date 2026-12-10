package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.config.ProofreadThreadPoolConfig;
import com.shiwensoft.frame.aigc.constant.ProofreadAnchorStatusEnum;
import com.shiwensoft.frame.aigc.constant.ProofreadHandleStatusEnum;
import com.shiwensoft.frame.aigc.constant.ProofreadJobStatusEnum;
import com.shiwensoft.frame.aigc.dto.AiProofreadCheckRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadDimensionRequest;
import com.shiwensoft.frame.aigc.entity.*;
import com.shiwensoft.frame.aigc.mapper.AiProofreadCheckJobMapper;
import com.shiwensoft.frame.aigc.service.*;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.proofread.PreparedProofreadContent;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorResolution;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorService;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadSearchSegment;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadSensitiveWordMatcher;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

/**
 * AI校对任务服务实现类
 * <p>
 * 实现AI文档校对的完整业务流程,是整个校对功能的核心实现。
 * 整合了文档解析、提示词构建、AI模型调用、结果解析等多个环节,
 * 支持按维度分步骤执行校对,并提供敏感词检测和领导人信息校验等扩展功能。
 * </p>
 *
 * <p>技术要点：</p>
 * <ul>
 *   <li>异步执行 - 使用@Async注解实现任务异步执行,避免阻塞主线程</li>
 *   <li>响应式编程 - 使用Reactor的Flux实现AI流式响应处理</li>
 *   <li>HTML清理 - 使用Jsoup清理HTML内容,去除样式和脚本</li>
 *   <li>敏感词检测 - 集成sensitive-word库实现快速敏感词匹配</li>
 *   <li>提示词模板 - 支持变量替换的提示词模板系统</li>
 *   <li>结果解析 - 解析AI返回的JSON格式结果</li>
 * </ul>
 *
 * <p>校对流程：</p>
 * <ol>
 *   <li>创建任务 → 保存文件 → 敏感词检查(可选)</li>
 *   <li>异步执行 → 加载模板 → 构建上下文 → 获取内容</li>
 *   <li>逐维度校对 → 更新进度 → 构建提示词 → 调用AI</li>
 *   <li>领导人检查(可选) → 解析结果 → 保存结果 → 更新状态</li>
 * </ol>
 *
 * @author lucent
 * @date 2025-11-17 11:15:52
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiProofreadCheckJobServiceImpl extends ServiceImpl<AiProofreadCheckJobMapper, AiProofreadCheckJobEntity> implements AiProofreadCheckJobService {

    // ==================== 常量定义 ====================

    /**
     * 校对System提示词模板代码
     */
    private static final String PROOFREAD_SYSTEM_TEMPLATE_CODE = "PROOFREAD_SYSTEM";

    /**
     * 校对User提示词模板代码
     */
    private static final String PROOFREAD_USER_TEMPLATE_CODE = "PROOFREAD_USER";

    /**
     * 敏感词结果分类名称
     */
    private static final String SENSITIVE_CATEGORY = "自定义差错";

    /**
     * 敏感词结果类型名称
     */
    private static final String SENSITIVE_TYPE = "敏感词";

    /**
     * 敏感词检查描述
     */
    private static final String SENSITIVE_DESCRIPTION = "敏感词汇请谨慎使用";

    /**
     * 敏感词修改建议
     */
    private static final String SENSITIVE_SUGGESTION = "请谨慎使用";

    /**
     * 自定义敏感词维度代码
     */
    private static final String CUSTOM_SENSITIVE_DIMENSION_CODE = "CUSTOM_SENSITIVE_WORD";

    /**
     * 自定义领导人维度代码
     */
    private static final String CUSTOM_LEADER_DIMENSION_CODE = "CUSTOM_LEADER";

    /**
     * 领导人检查结果分类名称
     */
    private static final String LEADER_RESULT_CATEGORY = "自定义错误";

    /**
     * 领导人检查System提示词模板代码
     */
    private static final String PROOFREAD_LEADER_SYSTEM_TEMPLATE_CODE = "PROOFREAD_LEADER_SYSTEM";

    /**
     * 领导人检查User提示词模板代码
     */
    private static final String PROOFREAD_LEADER_USER_TEMPLATE_CODE = "PROOFREAD_LEADER_USER";

    /**
     * 自定义分类代码
     */
    private static final String CUSTOM_CATEGORY_CODE = "CUSTOM";

	private static final int ANCHOR_CONTEXT_LENGTH = 16;

	private static final String PROOFREAD_ANCHOR_OUTPUT_INSTRUCTION = """

			## 命中定位字段
			每个问题对象必须额外返回以下字段：
			- blockId：原文所在 HTML 元素的 data-proofread-block-id 属性值
			- contextBefore：紧邻 text 之前的短前文，没有则返回空字符串
			- contextAfter：紧邻 text 之后的短后文，没有则返回空字符串
			text 必须逐字复制块内原文；不得返回或猜测字符偏移，块内范围由系统确定性计算。
			""";

    // ==================== 依赖注入 ====================

    private final AiPromptTemplateService aiPromptTemplateService;
    private final AiProofreadPromptBlockService aiProofreadPromptBlockService;
    private final AiProofreadCheckFileContentService aiProofreadCheckFileContentService;
    private final AiProofreadCheckJobResultService aiProofreadCheckJobResultService;
    private final ModelProvider modelProvider;
    private final AiProofreadCheckLeaderService aiProofreadCheckLeaderService;
    private final ProofreadThreadPoolConfig proofreadThreadPoolConfig;
	private final ProofreadAnchorService proofreadAnchorService;
	private final ObjectProvider<ProofreadSensitiveWordMatcher> proofreadSensitiveWordMatcherProvider;
	private final TransactionTemplate transactionTemplate;

    /**
     * 校对任务专用线程池
     */
    private final Executor proofreadTaskExecutor;

    // ==================== 公共接口实现 ====================

    @Override
    public Long startProofreadJob(AiProofreadCheckRequest request) {
		return createAndStartProofreadJob(request, null, null);
	}

	@Override
	public Long startProofreadRound(Long documentId, Integer roundNo, String fileName, String htmlContent,
			List<AiProofreadDimensionRequest> dimensions) {
		if (documentId == null || roundNo == null || roundNo < 1) {
			throw new CheckedException("审校轮次参数无效");
		}
		AiProofreadCheckRequest request = new AiProofreadCheckRequest();
		request.setFileName(fileName);
		request.setHtmlContent(htmlContent);
		request.setDimensions(dimensions);
		return createAndStartProofreadJob(request, documentId, roundNo);
	}

	@Override
	public AiProofreadCheckJobEntity getOwnedJob(Long jobId) {
		if (jobId == null) {
			return null;
		}
		FrameUser user = SecurityUtils.getUser();
		if (user == null || StrUtil.isBlank(user.getUsername())) {
			return null;
		}
		return this.lambdaQuery()
				.eq(AiProofreadCheckJobEntity::getId, jobId)
				.eq(AiProofreadCheckJobEntity::getCreateBy, user.getUsername())
				.one();
	}

	private Long createAndStartProofreadJob(AiProofreadCheckRequest request, Long documentId, Integer roundNo) {
        if (request == null || (StrUtil.isBlank(request.getFileContent()) && StrUtil.isBlank(request.getHtmlContent()))) {
            throw new CheckedException("待校对内容不能为空");
        }
		validateDimensions(request.getDimensions(), documentId != null);
		String markdownContent = request.getFileContent();
		String htmlContent = request.getHtmlContent();
		if (StrUtil.isNotBlank(htmlContent)) {
			htmlContent = proofreadAnchorService.prepare(htmlContent).normalizedHtml();
			request.setHtmlContent(htmlContent);
		}
		// 兼容旧接口：任务摘要仍优先保留调用方传入的 Markdown；实际执行固定读取文件内容快照中的 HTML。
		String storedContent = StrUtil.blankToDefault(markdownContent, htmlContent);
        AiProofreadCheckJobEntity jobEntity = new AiProofreadCheckJobEntity();
        jobEntity.setFileName(StrUtil.blankToDefault(request.getFileName(), "未命名文件"));
		jobEntity.setDocumentId(documentId);
		jobEntity.setRoundNo(roundNo);
		jobEntity.setDimensionConfig(JSONUtil.toJsonStr(request.getDimensions()));
        jobEntity.setFileContent(storedContent);
        jobEntity.setJobStatus(ProofreadJobStatusEnum.IN_PROGRESS.getCode());
        jobEntity.setError(null);
		if (!this.save(jobEntity)) {
			throw new CheckedException("创建审校任务失败");
		}
        try {
            persistFileContent(jobEntity.getId(), markdownContent, htmlContent);
        } catch (Exception ex) {
            log.error("任务{} 保存文件内容失败", jobEntity.getId(), ex);
			handleCreationFailure(jobEntity, "保存文件内容失败");
            throw new CheckedException("保存文件内容失败，请稍后再试");
        }

		try {
			dispatchProofreadJob(jobEntity.getId(), request, TenantContextHolder.getTenantId());
		}
		catch (Exception ex) {
			log.error("任务{} 异步调度失败", jobEntity.getId(), ex);
			handleCreationFailure(jobEntity, "启动审校任务失败");
			throw new CheckedException("启动审校任务失败，请稍后再试");
		}
		return jobEntity.getId();
	}

	private void dispatchProofreadJob(Long jobId, AiProofreadCheckRequest request, Long tenantId) {
		Runnable dispatch = () -> SpringUtil.getBean(AiProofreadCheckJobService.class)
				.executeProofreadJob(jobId, request, tenantId);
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

	private void validateDimensions(List<AiProofreadDimensionRequest> dimensions, boolean requireEnabledDimension) {
		if (CollUtil.isEmpty(dimensions)) {
			if (requireEnabledDimension) {
				throw new CheckedException("请至少选择一个校对维度");
			}
			return;
		}
		if (!validateDimensionNodes(dimensions, requireEnabledDimension) && requireEnabledDimension) {
			throw new CheckedException("请至少选择一个校对维度");
		}
	}

	private boolean validateDimensionNodes(List<AiProofreadDimensionRequest> dimensions, boolean requireCompleteNode) {
		boolean enabled = false;
		for (AiProofreadDimensionRequest dimension : dimensions) {
			if (dimension == null) {
				throw new CheckedException("校对维度配置无效");
			}
			if (requireCompleteNode && (StrUtil.isBlank(dimension.getCode()) || StrUtil.isBlank(dimension.getName())
					|| dimension.getEnabled() == null)) {
				throw new CheckedException("校对维度配置无效");
			}
			enabled |= Boolean.TRUE.equals(dimension.getEnabled());
			if (CollUtil.isNotEmpty(dimension.getChildren())) {
				enabled |= validateDimensionNodes(dimension.getChildren(), requireCompleteNode);
			}
		}
		return enabled;
	}

    @Override
    @Async
    public void executeProofreadJob(Long jobId, AiProofreadCheckRequest request, Long tenantId) {
		try {
			TenantBroker.runAs(tenantId, t -> {
            try {
				AiProofreadCheckJobEntity jobEntity = this.getById(jobId);
				if (jobEntity == null) {
					return;
				}
                // 加载 System + User 双消息模板
                AiPromptTemplateEntity systemTemplateEntity = aiPromptTemplateService.getByCode(PROOFREAD_SYSTEM_TEMPLATE_CODE);
                AiPromptTemplateEntity userTemplateEntity = aiPromptTemplateService.getByCode(PROOFREAD_USER_TEMPLATE_CODE);
                if (systemTemplateEntity == null || StrUtil.isBlank(systemTemplateEntity.getContent())) {
                    throw new CheckedException("校对System提示词模板未配置");
                }
                if (userTemplateEntity == null || StrUtil.isBlank(userTemplateEntity.getContent())) {
                    throw new CheckedException("校对User提示词模板未配置");
                }

				List<ProofreadTaskContext> taskContexts = buildTaskContexts(request.getDimensions());
					String snapshotContent = fetchJobFileContent(jobId, request);
					if (StrUtil.isBlank(snapshotContent)) {
						throw new CheckedException("待校对内容不存在或已删除");
					}
				// 所有命中先留在内存，最终与 COMPLETED 状态在同一事务中提交。
				List<AiProofreadCheckJobResultEntity> allResults = Collections.synchronizedList(new ArrayList<>());
					if (isSensitiveWordDimensionSelected(request.getDimensions())) {
						allResults.addAll(performSensitiveWordCheck(jobId, snapshotContent));
					}
					PreparedProofreadContent preparedContent = proofreadAnchorService.prepare(snapshotContent);
				String fileContent = preparedContent.modelInput();
                Map<String, String> promptBlockMap = loadPromptBlocks(taskContexts);
                AiNoMemoryStreamAssistantService streamAssistantService = modelProvider.getAiNoMemoryStreamAssistant(null)
                        .getValue();

                // System提示词是固定的
				String systemPrompt = systemTemplateEntity.getContent() + PROOFREAD_ANCHOR_OUTPUT_INSTRUCTION;
                String userTemplate = userTemplateEntity.getContent();

                // 分批并发执行
                int batchSize = proofreadThreadPoolConfig.getBatchSize();
                List<List<ProofreadTaskContext>> batches = CollUtil.split(taskContexts, batchSize);

                for (List<ProofreadTaskContext> batch : batches) {
                    // 批次内并发执行
                    List<CompletableFuture<List<AiProofreadCheckJobResultEntity>>> futures = batch.stream()
                            .map(context -> CompletableFuture.supplyAsync(
                                    () -> TenantBroker.applyAs(tenantId, innerT -> executeSingleDimension(jobEntity, context, systemPrompt, userTemplate,
											fileContent, preparedContent, promptBlockMap, new ArrayList<>(allResults), streamAssistantService)),
                                    proofreadTaskExecutor))
                            .toList();

                    // 等待当前批次全部完成
                    CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

                    // 收集本批次结果
                    for (CompletableFuture<List<AiProofreadCheckJobResultEntity>> future : futures) {
                        List<AiProofreadCheckJobResultEntity> result = future.join();
                        if (CollUtil.isNotEmpty(result)) {
                            allResults.addAll(result);
                        }
                    }
                }

				performLeaderCheckIfNeeded(jobEntity, request, fileContent, preparedContent, streamAssistantService, allResults);

                markJobCompleted(jobEntity, allResults);
            } catch (Exception ex) {
                log.error("AI校对任务{}执行失败", jobId, ex);
				markJobFailed(jobId, ex);
            }
			});
		}
		catch (Exception ex) {
			log.error("AI校对任务{}失败状态收口异常", jobId, ex);
		}
    }

	private void markJobFailed(Long jobId, Exception exception) {
		String errorMsg = exception.getMessage();
		if (StrUtil.isBlank(errorMsg)) {
			errorMsg = exception.getClass().getSimpleName();
		}
		String truncatedError = StrUtil.sub(errorMsg, 0, Math.min(errorMsg.length(), 500));
		boolean updated = this.lambdaUpdate()
					.eq(AiProofreadCheckJobEntity::getId, jobId)
					.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.IN_PROGRESS.getCode())
				.set(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.FAILED.getCode())
				.set(AiProofreadCheckJobEntity::getFinishTime, LocalDateTime.now())
				.set(AiProofreadCheckJobEntity::getError, truncatedError)
				.set(AiProofreadCheckJobEntity::getProcessInfo, null)
				.update();
		if (!updated) {
			log.warn("AI校对任务{}失败状态未能持久化", jobId);
		}
	}

    @Override
    public AiProofreadCheckJobEntity getJobDetailWithHtml(Long jobId) {
		AiProofreadCheckJobEntity jobEntity = getOwnedJob(jobId);
        if (jobEntity == null) {
            return null;
        }
        AiProofreadCheckFileContentEntity fileContentEntity = loadJobFileContent(jobId);
        if (fileContentEntity != null) {
            jobEntity.setFileContent(fileContentEntity.getHtmlContent());
        }
        return jobEntity;
    }

    // ==================== 私有辅助方法 ====================

    /**
     * 执行单个维度的校对任务
     * <p>
     * 在线程池中并发执行单个维度的AI校对。
     * 包括：更新进度、构建提示词、调用AI、解析结果。
     * </p>
     *
     * @param jobEntity              任务实体
     * @param context                任务上下文(维度信息)
     * @param systemPrompt           System提示词
     * @param userTemplate           User提示词模板
     * @param fileContent            文件内容
     * @param promptBlockMap         提示词块映射
     * @param existingResults        已有的校对结果(用于去重)
     * @param streamAssistantService AI流式服务
     * @return 本维度的校对结果列表
     */
    private List<AiProofreadCheckJobResultEntity> executeSingleDimension(
            AiProofreadCheckJobEntity jobEntity,
            ProofreadTaskContext context,
            String systemPrompt,
            String userTemplate,
            String fileContent,
			PreparedProofreadContent preparedContent,
            Map<String, String> promptBlockMap,
            List<AiProofreadCheckJobResultEntity> existingResults,
            AiNoMemoryStreamAssistantService streamAssistantService) {
        try {
            updateJobProcess(jobEntity, StrUtil.format("正在检查: {}", context.getDimensionName()));

            String userPrompt = buildUserPrompt(userTemplate, fileContent, context, promptBlockMap, existingResults);
            if (StrUtil.isBlank(userPrompt)) {
                log.warn("任务{} 维度{}未获取到任何提示词片段，跳过", jobEntity.getId(), context.getDimensionName());
                return Collections.emptyList();
            }

			String aiResponse = streamAssistantService.chat(systemPrompt, userPrompt)
					.doOnError(error -> log.error("任务{} 维度{}AI调用失败", jobEntity.getId(),
							context.getDimensionName(), error))
                    .collectList()
                    .map(list -> String.join(StrUtil.EMPTY, list))
                    .block();

			return parseResult(aiResponse, jobEntity.getId(), preparedContent);
        } catch (Exception ex) {
            log.error("任务{} 维度{}执行异常", jobEntity.getId(), context.getDimensionName(), ex);
			throw new CheckedException(StrUtil.format("维度“{}”检查失败", context.getDimensionName()));
        }
    }

    /**
     * 持久化文件内容到数据库
     * <p>
     * 将Markdown和HTML格式的文件内容保存到独立的文件内容表中。
     * 这样做的目的是将大文本字段与任务表分离,优化查询性能。
     * </p>
     *
     * @param jobId       任务ID
     * @param mdContent   Markdown格式的文件内容,可为null
     * @param htmlContent HTML格式的文件内容,可为null
     */
    private void persistFileContent(Long jobId, String mdContent, String htmlContent) {
        AiProofreadCheckFileContentEntity fileContentEntity = new AiProofreadCheckFileContentEntity();
        fileContentEntity.setJobId(jobId);
        fileContentEntity.setMdContent(mdContent);
        fileContentEntity.setHtmlContent(htmlContent);
		if (!aiProofreadCheckFileContentService.save(fileContentEntity)) {
			throw new CheckedException("保存审校文件快照失败");
		}
    }

    /**
     * 执行敏感词检查
     * <p>
     * 使用sensitive-word库对文档内容进行敏感词匹配检测。
     * 检测到的敏感词会作为校对结果保存,提醒用户注意。
     * </p>
     *
     * <p>实现流程：</p>
     * <ol>
     *   <li>使用审校专用匹配器查找所有匹配的敏感词</li>
     *   <li>去重处理,保持发现顺序</li>
     *   <li>为每个敏感词创建结果记录</li>
     *   <li>批量保存到结果表</li>
     * </ol>
     *
     * @param jobId           任务ID
     * @param originalContent 待检查的原始内容
     * @throws CheckedException 当敏感词检查失败时抛出
     */
	public List<AiProofreadCheckJobResultEntity> performSensitiveWordCheck(Long jobId, String originalContent) {
		if (jobId == null || StrUtil.isBlank(originalContent)) {
			return List.of();
		}
		try {
			PreparedProofreadContent preparedContent = proofreadAnchorService.prepare(originalContent);
			String plainText = preparedContent.searchSegments().stream()
					.map(ProofreadSearchSegment::text)
					.collect(Collectors.joining(StrUtil.LF));
				ProofreadSensitiveWordMatcher matcher = proofreadSensitiveWordMatcherProvider.getObject();
			List<String> matchedWords = matcher.findAll(plainText);
			if (CollUtil.isEmpty(matchedWords)) {
				return List.of();
            }
            Set<String> uniqueWords = matchedWords.stream()
                    .filter(StrUtil::isNotBlank)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
			if (uniqueWords.isEmpty()) {
				return List.of();
            }
			List<AiProofreadCheckJobResultEntity> sensitiveResults = new ArrayList<>();
			for (ProofreadSearchSegment segment : preparedContent.searchSegments()) {
				for (String word : uniqueWords) {
					int searchFrom = 0;
					while (searchFrom <= segment.text().length() - word.length()) {
						int localStartOffset = segment.text().indexOf(word, searchFrom);
						if (localStartOffset < 0) {
							break;
						}
						int localEndOffset = localStartOffset + word.length();
						sensitiveResults.add(
								createSensitiveResult(jobId, word, segment, localStartOffset, localEndOffset));
						searchFrom = localStartOffset + 1;
					}
				}
			}
			if (sensitiveResults.isEmpty()) {
				for (String word : uniqueWords) {
					sensitiveResults.add(createSensitiveResult(jobId, word, null, null, null));
				}
			}
			return sensitiveResults;
		} catch (Exception ex) {
            log.error("任务{} 敏感词检查失败", jobId, ex);
			throw new CheckedException("敏感词检查失败，请稍后再试");
		}
	}

	private AiProofreadCheckJobResultEntity createSensitiveResult(Long jobId, String word,
			ProofreadSearchSegment segment, Integer localStartOffset, Integer localEndOffset) {
		AiProofreadCheckJobResultEntity entity = new AiProofreadCheckJobResultEntity();
		entity.setJobId(jobId);
		entity.setCategory(SENSITIVE_CATEGORY);
		entity.setIssueType(SENSITIVE_TYPE);
		entity.setIssueText(word);
		entity.setDescription(SENSITIVE_DESCRIPTION);
		entity.setSuggestion(SENSITIVE_SUGGESTION);
		entity.setChangeTo(null);
		entity.setHandleStatus(ProofreadHandleStatusEnum.PENDING.getCode());
		if (segment == null || localStartOffset == null || localEndOffset == null) {
			entity.setAnchorStatus(ProofreadAnchorStatusEnum.UNRESOLVED.getCode());
			return entity;
		}
		entity.setBlockId(segment.blockId());
		entity.setBlockOrder(segment.blockOrder());
		entity.setStartOffset(segment.startOffset() + localStartOffset);
		entity.setEndOffset(segment.startOffset() + localEndOffset);
		entity.setContextBefore(segment.text().substring(
				Math.max(0, localStartOffset - ANCHOR_CONTEXT_LENGTH), localStartOffset));
		entity.setContextAfter(segment.text().substring(localEndOffset,
				Math.min(segment.text().length(), localEndOffset + ANCHOR_CONTEXT_LENGTH)));
		entity.setAnchorStatus(ProofreadAnchorStatusEnum.LOCATED.getCode());
		return entity;
	}

    /**
     * 判断用户是否选择了敏感词检查维度
     * <p>
     * 递归遍历维度树,查找是否包含并启用了敏感词维度。
     * 敏感词维度的code为CUSTOM_SENSITIVE_DIMENSION_CODE。
     * </p>
     *
     * @param dimensions 用户选择的维度列表
     * @return true-选择了敏感词维度, false-未选择
     */
    private boolean isSensitiveWordDimensionSelected(List<AiProofreadDimensionRequest> dimensions) {
        if (CollUtil.isEmpty(dimensions)) {
            return false;
        }
        for (AiProofreadDimensionRequest dimension : dimensions) {
            if (StrUtil.equals(CUSTOM_SENSITIVE_DIMENSION_CODE, dimension.getCode()) && isDimensionEnabled(dimension)) {
                return true;
            }
            if (isSensitiveWordDimensionSelected(dimension.getChildren())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断用户是否选择了领导人检查维度
     * <p>
     * 遍历维度树的二级节点,查找是否包含并启用了领导人维度。
     * 领导人维度的code为CUSTOM_LEADER_DIMENSION_CODE。
     * </p>
     *
     * @param dimensions 用户选择的维度列表
     * @return true-选择了领导人维度, false-未选择
     */
    private boolean isLeaderDimensionSelected(List<AiProofreadDimensionRequest> dimensions) {
        if (CollUtil.isEmpty(dimensions)) {
            return false;
        }
        for (AiProofreadDimensionRequest levelOne : dimensions) {
            List<AiProofreadDimensionRequest> levelTwoList = levelOne.getChildren();
            if (CollUtil.isEmpty(levelTwoList)) {
                continue;
            }
            for (AiProofreadDimensionRequest levelTwo : levelTwoList) {
                if (StrUtil.equals(CUSTOM_LEADER_DIMENSION_CODE, levelTwo.getCode()) && isDimensionEnabled(levelTwo)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 递归判断维度或其子维度是否被启用
     * <p>
     * 深度优先遍历维度树,只要有任何一个节点的enabled为true,就返回true。
     * </p>
     *
     * @param dimension 待判断的维度
     * @return true-维度或其子维度被启用, false-未启用
     */
    private boolean isDimensionEnabled(AiProofreadDimensionRequest dimension) {
        if (dimension == null) {
            return false;
        }
        if (Boolean.TRUE.equals(dimension.getEnabled())) {
            return true;
        }
        List<AiProofreadDimensionRequest> children = dimension.getChildren();
        if (CollUtil.isEmpty(children)) {
            return false;
        }
        for (AiProofreadDimensionRequest child : children) {
            if (isDimensionEnabled(child)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 获取任务的文件内容用于校对
     * <p>
     * 优先读取数据库中的不可变任务快照；仅在快照不存在时回退到请求内容。
     * 获取到内容后会进行HTML清理,去除样式、脚本等干扰信息。
     * </p>
     *
     * @param jobId   任务ID
     * @param request 校对请求对象,可能包含文件内容
     * @return 清理后的文件内容,用于提交给AI;如果获取失败返回null
     */
    private String fetchJobFileContent(Long jobId, AiProofreadCheckRequest request) {
        String htmlContent = null;
		AiProofreadCheckFileContentEntity fileContentEntity = loadJobFileContent(jobId);
		if (fileContentEntity != null) {
			htmlContent = StrUtil.blankToDefault(fileContentEntity.getHtmlContent(), fileContentEntity.getMdContent());
		}
		if (StrUtil.isBlank(htmlContent) && request != null) {
			htmlContent = StrUtil.blankToDefault(request.getHtmlContent(), request.getFileContent());
		}
        if (StrUtil.isBlank(htmlContent)) {
            return null;
        }
        return cleanHtmlForProofread(htmlContent);
    }

    /**
     * 从数据库加载任务的文件内容
     * <p>
     * 按ID倒序查询,获取最新的一条文件内容记录。
     * </p>
     *
     * @param jobId 任务ID
     * @return 文件内容实体对象,包含Markdown和HTML两种格式;如果不存在返回null
     */
    private AiProofreadCheckFileContentEntity loadJobFileContent(Long jobId) {
        if (jobId == null) {
            return null;
        }
        return aiProofreadCheckFileContentService.lambdaQuery()
                .eq(AiProofreadCheckFileContentEntity::getJobId, jobId)
                .orderByDesc(AiProofreadCheckFileContentEntity::getId)
                .last("limit 1")
                .one();
    }

    /**
     * 清理HTML内容用于AI校对
     * <p>
     * 去除HTML中的样式、脚本等干扰信息,保留纯净的内容结构。
     * 这样可以减少AI处理的token数量,提高校对准确性。
     * </p>
     *
     * <p>清理规则：</p>
     * <ul>
     *   <li>移除所有style和script标签</li>
     *   <li>移除所有元素的style和class属性</li>
	 *   <li>移除图片二进制地址，避免内嵌 Base64 进入模型上下文</li>
     *   <li>保留空内容块，确保稳定块标识及块顺序与工作副本一致</li>
     *   <li>保持原有的HTML结构</li>
     * </ul>
     *
     * @param htmlContent 原始HTML内容
     * @return 清理后的HTML内容;如果清理失败返回原始内容
     */
    private String cleanHtmlForProofread(String htmlContent) {
        try {
            Document document = Jsoup.parse(htmlContent);
            document.outputSettings(new Document.OutputSettings().prettyPrint(false));
            document.select("style,script").remove();
            for (Element element : document.getAllElements()) {
                element.removeAttr("style");
                element.removeAttr("class");
            }
			document.select("img").forEach(image -> {
				image.removeAttr("src");
				image.removeAttr("srcset");
			});
            Element body = document.body();
            if (body == null) {
                return null;
            }
            String cleanedHtml = body.html();
            return StrUtil.isBlank(cleanedHtml) ? null : cleanedHtml.trim();
        } catch (Exception ex) {
            log.warn("清理HTML内容失败，回退至原始HTML", ex);
            return StrUtil.trim(htmlContent);
        }
    }

    /**
     * 标记任务为完成状态并保存结果
     * <p>
     * 批量保存所有校对结果,更新任务状态为"已完成",
     * 清空进度信息和错误信息,记录完成时间。
     * </p>
     *
     * @param jobEntity 任务实体对象
     * @param results   所有的校对结果列表
     */
	private void markJobCompleted(AiProofreadCheckJobEntity jobEntity, List<AiProofreadCheckJobResultEntity> results) {
		transactionTemplate.executeWithoutResult(status -> {
			if (CollUtil.isNotEmpty(results)) {
				List<AiProofreadCheckJobResultEntity> validResults = filterAndDeduplicateResults(results);
				if (CollUtil.isNotEmpty(validResults)) {
					String operator = StrUtil.blankToDefault(jobEntity.getCreateBy(), jobEntity.getUpdateBy());
					validResults.forEach(result -> {
						if (StrUtil.isBlank(result.getCreateBy())) {
							result.setCreateBy(operator);
						}
						if (StrUtil.isBlank(result.getUpdateBy())) {
							result.setUpdateBy(operator);
						}
					});
					if (!aiProofreadCheckJobResultService.saveBatch(validResults)) {
						throw new CheckedException("保存审校结果失败");
					}
				}
			}
			boolean updated = this.lambdaUpdate()
					.eq(AiProofreadCheckJobEntity::getId, jobEntity.getId())
					.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.IN_PROGRESS.getCode())
					.set(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.COMPLETED.getCode())
					.set(AiProofreadCheckJobEntity::getFinishTime, LocalDateTime.now())
					.set(AiProofreadCheckJobEntity::getError, null)
					.set(AiProofreadCheckJobEntity::getProcessInfo, null)
					.update();
			if (!updated) {
				throw new CheckedException("审校任务已结束，忽略迟到结果");
			}
		});
	}

	private List<AiProofreadCheckJobResultEntity> filterAndDeduplicateResults(
			List<AiProofreadCheckJobResultEntity> results) {
		Set<String> locatedKeys = new HashSet<>();
		return results.stream()
				.filter(result -> StrUtil.isNotBlank(result.getIssueType()) && StrUtil.isNotBlank(result.getIssueText()))
				.filter(result -> {
					if (!ProofreadAnchorStatusEnum.LOCATED.getCode().equals(result.getAnchorStatus())
							|| StrUtil.isBlank(result.getBlockId()) || result.getStartOffset() == null
							|| result.getEndOffset() == null) {
						return true;
					}
					String key = StrUtil.join("\u001F", result.getCategory(), result.getIssueType(), result.getIssueText(),
							result.getBlockId(), result.getStartOffset(), result.getEndOffset());
					return locatedKeys.add(key);
				})
				.toList();
	}

	private void handleCreationFailure(AiProofreadCheckJobEntity jobEntity, String error) {
		if (jobEntity.getDocumentId() == null) {
			cleanupJobData(jobEntity.getId());
			return;
		}
		jobEntity.setJobStatus(ProofreadJobStatusEnum.FAILED.getCode());
		jobEntity.setFinishTime(LocalDateTime.now());
		jobEntity.setError(StrUtil.sub(StrUtil.blankToDefault(error, "创建审校轮次失败"), 0, 500));
		jobEntity.setProcessInfo(null);
		if (!this.updateById(jobEntity)) {
			log.error("任务{} 创建失败后无法持久化失败状态", jobEntity.getId());
		}
	}

    /**
     * 清理任务相关的所有数据
     * <p>
     * 删除任务记录、文件内容记录、结果记录。
     * 通常在任务创建失败时调用,避免产生脏数据。
     * </p>
     *
     * @param jobId 任务ID
     */
    private void cleanupJobData(Long jobId) {
        if (jobId == null) {
            return;
        }
        this.removeById(jobId);
        aiProofreadCheckFileContentService.lambdaUpdate()
                .eq(AiProofreadCheckFileContentEntity::getJobId, jobId)
                .remove();
        aiProofreadCheckJobResultService.lambdaUpdate()
                .eq(AiProofreadCheckJobResultEntity::getJobId, jobId)
                .remove();
    }

    /**
     * 更新任务的当前执行进度
     * <p>
     * 在执行每个维度的校对时调用,更新process字段,
     * 让用户了解当前正在处理哪个维度。
     * </p>
     *
     * @param jobEntity   任务实体对象
     * @param processName 当前执行的进度描述,如"正在检查:格式规范"
     */
    private synchronized void updateJobProcess(AiProofreadCheckJobEntity jobEntity, String processName) {
        if (jobEntity == null || jobEntity.getId() == null) {
            return;
        }
        try {
            jobEntity.setProcessInfo(processName);
			this.lambdaUpdate()
					.eq(AiProofreadCheckJobEntity::getId, jobEntity.getId())
					.eq(AiProofreadCheckJobEntity::getJobStatus, ProofreadJobStatusEnum.IN_PROGRESS.getCode())
					.set(AiProofreadCheckJobEntity::getProcessInfo, processName)
					.set(AiProofreadCheckJobEntity::getUpdateTime, LocalDateTime.now())
                    .update();
        } catch (Exception ex) {
            log.warn("任务{} 更新当前进度失败: {}", jobEntity.getId(), processName, ex);
        }
    }

    /**
     * 批量加载提示词块内容
     * <p>
     * 根据任务上下文中的维度code,从提示词块表中批量加载对应的提示词内容。
     * 返回Map方便后续快速查找。
     * </p>
     *
     * @param contexts 任务上下文列表,包含需要的提示词块code
     * @return 维度code -> 提示词内容的映射
     */
    private Map<String, String> loadPromptBlocks(List<ProofreadTaskContext> contexts) {
        Set<String> codes = contexts.stream()
                .flatMap(context -> context.getPromptNodes().stream())
                .map(ProofreadPromptNode::getCode)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(HashSet::new));
        if (codes.isEmpty()) {
            return Collections.emptyMap();
        }
        List<AiProofreadPromptBlockEntity> blockEntities = aiProofreadPromptBlockService.lambdaQuery()
                .in(AiProofreadPromptBlockEntity::getDimensionCode, codes)
                .list();
        Map<String, String> blockMap = new HashMap<>(blockEntities.size());
        for (AiProofreadPromptBlockEntity entity : blockEntities) {
            blockMap.put(entity.getDimensionCode(), entity.getPromptContent());
        }
        return blockMap;
    }

    /**
     * 构建发送给AI的User Message提示词
     * <p>
     * 将User提示词模板中的变量替换为实际值,组装成User Message。
     * 支持的变量包括: CHECK_DESC(检查描述), CONTENT(文档内容),
     * CURRENT_TIME(当前时间), JOB_RESULT(已有结果)。
     * </p>
     *
     * <p>构建流程：</p>
     * <ol>
     *   <li>从提示词块Map中获取各个维度的提示词片段</li>
     *   <li>如果某个维度缺少提示词块,使用默认格式"- 维度名称"</li>
     *   <li>组装检查描述: "分类名 - 维度名\n片段1\n片段2..."</li>
     *   <li>将检查描述、文档内容等变量填充到模板中</li>
     * </ol>
     *
     * @param template        User提示词模板,包含变量占位符
     * @param content         文档内容
     * @param context         任务上下文,包含维度信息
     * @param blockMap        维度code -> 提示词内容的映射
     * @param existingResults 已有的校对结果,用于避免重复检查
     * @return User Message提示词;如果模板为空或没有可用的提示词块返回null
     */
    private String buildUserPrompt(String template, String content, ProofreadTaskContext context, Map<String, String> blockMap,
                                   List<AiProofreadCheckJobResultEntity> existingResults) {
        if (StrUtil.isBlank(template)) {
            return null;
        }
        List<String> blockTexts = new ArrayList<>();
        for (ProofreadPromptNode node : context.getPromptNodes()) {
            String text = blockMap.get(node.getCode());
            if (StrUtil.isBlank(text)) {
                text = StrUtil.format("- {}", node.getName());
            }
            blockTexts.add(text);
        }
        if (blockTexts.isEmpty()) {
            return null;
        }
        String prefix;
        if (context.hasLeafNodes()) {
            prefix = StrUtil.EMPTY;
        } else {
            prefix = StrUtil.format("{} - {}\n", context.getCategoryName(), context.getDimensionName());
        }
        String checkDesc = prefix + String.join(StrUtil.LF, blockTexts);
        Map<String, Object> promptParams = new HashMap<>(4);
        promptParams.put("CHECK_DESC", checkDesc);
        promptParams.put("CONTENT", content);
        promptParams.put("CURRENT_TIME", DateUtil.now());
        promptParams.put("JOB_RESULT", buildJobResultJson(existingResults));
        return PromptBuilder.renderString(template, promptParams);
    }

    /**
     * 将已有的校对结果转换为JSON字符串
     * <p>
     * 用于传递给AI模型,让AI了解已经检查出的问题,避免重复检查。
     * 只包含核心字段: text, category, type, description, suggestion, changeTo。
     * </p>
     *
     * @param existingResults 已有的校对结果列表
     * @return JSON数组字符串;如果结果为空返回"[]"
     */
    private String buildJobResultJson(List<AiProofreadCheckJobResultEntity> existingResults) {
        if (CollUtil.isEmpty(existingResults)) {
            return "[]";
        }
        JSONArray array = new JSONArray(existingResults.size());
        for (AiProofreadCheckJobResultEntity result : existingResults) {
            JSONObject json = new JSONObject();
            json.set("text", result.getIssueText());
            json.set("category", result.getCategory());
            json.set("type", result.getIssueType());
            json.set("description", result.getDescription());
			json.set("suggestion", result.getSuggestion());
			json.set("changeTo", result.getChangeTo());
			json.set("blockId", result.getBlockId());
			json.set("contextBefore", result.getContextBefore());
			json.set("contextAfter", result.getContextAfter());
			array.add(json);
        }
        return array.toString();
    }

    /**
     * 根据用户选择的维度构建任务上下文列表
     * <p>
     * 将用户选择的多层级维度树转换为扁平化的任务上下文列表。
     * 每个任务上下文代表一次AI调用,包含该次调用需要检查的维度和提示词节点。
     * </p>
     *
     * <p>构建规则：</p>
     * <ul>
     *   <li>只处理非自定义分类的维度(CUSTOM分类单独处理)</li>
     *   <li>遍历一级分类下的二级维度</li>
     *   <li>收集二级维度下启用的三级叶子节点</li>
     *   <li>如果没有叶子节点被选中但二级维度本身被选中,则使用二级维度</li>
     *   <li>为每个二级维度创建一个任务上下文</li>
     * </ul>
     *
     * @param dimensions 用户选择的维度树,通常包含三级结构
     * @return 任务上下文列表,每个元素代表一次AI校对调用
     */
    private List<ProofreadTaskContext> buildTaskContexts(List<AiProofreadDimensionRequest> dimensions) {
        if (CollUtil.isEmpty(dimensions)) {
            return Collections.emptyList();
        }
        List<ProofreadTaskContext> contexts = new ArrayList<>();
        for (AiProofreadDimensionRequest levelOne : dimensions) {
            if (StrUtil.equals(CUSTOM_CATEGORY_CODE, levelOne.getCode())) {
                continue;
            }
            List<AiProofreadDimensionRequest> levelTwoList = levelOne.getChildren();
            if (CollUtil.isEmpty(levelTwoList)) {
                continue;
            }
            for (AiProofreadDimensionRequest levelTwo : levelTwoList) {
                List<ProofreadPromptNode> promptNodes = new ArrayList<>();
                collectLeafNodes(levelTwo.getChildren(), promptNodes);
                boolean hasLeafSelected = CollUtil.isNotEmpty(promptNodes);
                boolean levelTwoEnabled = Boolean.TRUE.equals(levelTwo.getEnabled());
                if (!hasLeafSelected && !levelTwoEnabled) {
                    continue;
                }
                if (!hasLeafSelected) {
                    promptNodes.add(new ProofreadPromptNode(levelTwo.getCode(), levelTwo.getName()));
                }
                contexts.add(new ProofreadTaskContext(levelOne.getName(), levelTwo.getName(), promptNodes, hasLeafSelected));
            }
        }
        return contexts;
    }

    /**
     * 递归收集已启用的叶子节点
     * <p>
     * 深度优先遍历维度树,收集所有enabled为true的叶子节点(没有子节点的节点)。
     * </p>
     *
     * @param nodes     待遍历的节点列表
     * @param collector 用于收集结果的列表,叶子节点会添加到此列表中
     */
    private void collectLeafNodes(List<AiProofreadDimensionRequest> nodes, List<ProofreadPromptNode> collector) {
        if (CollUtil.isEmpty(nodes)) {
            return;
        }
        for (AiProofreadDimensionRequest node : nodes) {
            List<AiProofreadDimensionRequest> children = node.getChildren();
            if (CollUtil.isEmpty(children)) {
                if (Boolean.TRUE.equals(node.getEnabled())) {
                    collector.add(new ProofreadPromptNode(node.getCode(), node.getName()));
                }
            } else {
                collectLeafNodes(children, collector);
            }
        }
    }

    /**
     * 解析AI返回的校对结果
     * <p>
     * AI返回的是JSON数组格式的结果,每个元素代表一个检测到的问题。
     * 支持容错处理,会尝试提取JSON部分并解析。
     * </p>
     *
     * <p>JSON格式示例：</p>
     * <pre>
     * [
     *   {
     *     "text": "问题文本",
     *     "category": "分类",
     *     "type": "类型",
     *     "description": "问题描述",
     *     "suggestion": "修改建议",
     *     "changeTo": "建议修改为"
     *   }
     * ]
     * </pre>
     *
     * @param response AI返回的原始响应文本
     * @param jobId    任务ID,用于关联结果
	 * @return 校对结果实体列表
	 * @throws CheckedException 模型返回为空或无法解析为结果数组时抛出
     */
	private List<AiProofreadCheckJobResultEntity> parseResult(String response, Long jobId,
			PreparedProofreadContent preparedContent) {
        if (StrUtil.isBlank(response)) {
			throw new CheckedException("AI 校对结果为空");
        }
        try {
            String trimmed = response.trim();
            int start = trimmed.indexOf('[');
            int end = trimmed.lastIndexOf(']');
            if (start >= 0 && end >= start) {
                trimmed = trimmed.substring(start, end + 1);
            }
			JSONArray array = JSONUtil.parseArray(JSONRepairUtil.repair(trimmed));
            List<AiProofreadCheckJobResultEntity> results = new ArrayList<>(array.size());
            for (Object object : array) {
                JSONObject jsonObject = (JSONObject) object;
                AiProofreadCheckJobResultEntity entity = new AiProofreadCheckJobResultEntity();
                entity.setJobId(jobId);
                entity.setIssueText(jsonObject.getStr("text"));
                entity.setCategory(jsonObject.getStr("category"));
                entity.setIssueType(jsonObject.getStr("type"));
				entity.setDescription(jsonObject.getStr("description"));
				entity.setSuggestion(jsonObject.getStr("suggestion"));
				entity.setChangeTo(jsonObject.getStr("changeTo"));
				entity.setContextBefore(jsonObject.getStr("contextBefore"));
				entity.setContextAfter(jsonObject.getStr("contextAfter"));
				entity.setHandleStatus(ProofreadHandleStatusEnum.PENDING.getCode());
				ProofreadAnchorResolution resolution = proofreadAnchorService.resolve(preparedContent,
						jsonObject.getStr("blockId"), entity.getIssueText(), entity.getContextBefore(), entity.getContextAfter());
				entity.setBlockId(resolution.blockId());
				entity.setBlockOrder(resolution.blockOrder());
				entity.setStartOffset(resolution.startOffset());
				entity.setEndOffset(resolution.endOffset());
				entity.setAnchorStatus(resolution.status().name());
                results.add(entity);
            }
            return results;
        } catch (Exception ex) {
            log.error("解析AI校对结果失败, jobId={}, response={}", jobId, response, ex);
			throw new CheckedException("解析 AI 校对结果失败");
        }
    }

    /**
     * 校对任务上下文
     * <p>
     * 内部类,用于封装一次AI校对调用所需的上下文信息。
     * 包含分类名称、维度名称、提示词节点列表等。
     * </p>
     */
    private static final class ProofreadTaskContext {
        private final String categoryName;
        private final String dimensionName;
        private final List<ProofreadPromptNode> promptNodes;
        private final boolean hasLeafNodes;

        /**
         * 构造函数
         *
         * @param categoryName  一级分类名称,如"格式规范"
         * @param dimensionName 二级维度名称,如"标点符号"
         * @param promptNodes   需要检查的提示词节点列表
         * @param hasLeafNodes  是否包含三级叶子节点
         */
        ProofreadTaskContext(String categoryName, String dimensionName, List<ProofreadPromptNode> promptNodes, boolean hasLeafNodes) {
            this.categoryName = StrUtil.blankToDefault(categoryName, "未知分类");
            this.dimensionName = StrUtil.blankToDefault(dimensionName, "未命名维度");
            this.promptNodes = promptNodes;
            this.hasLeafNodes = hasLeafNodes;
        }

        public String getCategoryName() {
            return categoryName;
        }

        public String getDimensionName() {
            return dimensionName;
        }

        public List<ProofreadPromptNode> getPromptNodes() {
            return promptNodes;
        }

        public boolean hasLeafNodes() {
            return hasLeafNodes;
        }
    }

    /**
     * 提示词节点
     * <p>
     * 内部类,用于封装一个维度对应的提示词信息。
     * 包含维度code(用于查找提示词块)和维度name(用于默认提示词)。
     * </p>
     */
    private static final class ProofreadPromptNode {
        private final String code;
        private final String name;

        /**
         * 构造函数
         *
         * @param code 维度代码,用于查找提示词块
         * @param name 维度名称,用于生成默认提示词
         */
        ProofreadPromptNode(String code, String name) {
            this.code = code;
            this.name = StrUtil.blankToDefault(name, code);
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }

    /**
     * 如果需要则执行领导人信息检查
     * <p>
     * 专门用于检查文档中涉及领导人的内容,如姓名拼写、职务称谓等。
     * 使用用户自定义的领导人清单进行检查,确保相关内容的准确性。
     * </p>
     *
     * <p>执行条件：</p>
     * <ul>
     *   <li>用户勾选了领导人检查维度</li>
     *   <li>用户配置了领导人清单</li>
     *   <li>领导人检查模板已配置</li>
     * </ul>
     *
     * <p>检查流程：</p>
     * <ol>
     *   <li>加载用户的领导人清单</li>
     *   <li>加载领导人检查提示词模板</li>
     *   <li>将领导人清单转换为文本格式</li>
     *   <li>构建提示词并调用AI模型</li>
     *   <li>解析结果并标记为"自定义错误"分类</li>
     *   <li>将结果添加到总结果列表中</li>
     * </ol>
     *
     * @param jobEntity        任务实体对象
     * @param request          校对请求对象
     * @param fileContent      文档内容
     * @param assistantService AI助手服务
     * @param resultCollector  结果收集器,检查结果会添加到此列表
     */
	private void performLeaderCheckIfNeeded(AiProofreadCheckJobEntity jobEntity,
											AiProofreadCheckRequest request,
											String fileContent,
											PreparedProofreadContent preparedContent,
											AiNoMemoryStreamAssistantService assistantService,
                                            List<AiProofreadCheckJobResultEntity> resultCollector) {
        if (jobEntity == null || request == null || StrUtil.isBlank(fileContent) || assistantService == null) {
            return;
        }
        if (!isLeaderDimensionSelected(request.getDimensions())) {
            return;
        }
        List<AiProofreadCheckLeaderEntity> leaderList = loadLeaderList(jobEntity.getCreateBy());
        if (CollUtil.isEmpty(leaderList)) {
            log.warn("任务{} 勾选领导相关检查但未配置领导清单", jobEntity.getId());
            return;
        }
        // 加载 System + User 双消息模板
        AiPromptTemplateEntity systemTemplate = aiPromptTemplateService.getByCode(PROOFREAD_LEADER_SYSTEM_TEMPLATE_CODE);
        AiPromptTemplateEntity userTemplate = aiPromptTemplateService.getByCode(PROOFREAD_LEADER_USER_TEMPLATE_CODE);
        if (systemTemplate == null || StrUtil.isBlank(systemTemplate.getContent())) {
            throw new CheckedException("领导相关System提示词模板未配置");
        }
        if (userTemplate == null || StrUtil.isBlank(userTemplate.getContent())) {
            throw new CheckedException("领导相关User提示词模板未配置");
        }
        // 渲染User提示词
        Map<String, Object> params = new HashMap<>(4);
        params.put("CURRENT_TIME", DateUtil.now());
        params.put("LEADER_TABLE", buildLeaderTableText(leaderList));
        params.put("CONTENT", fileContent);
        String userPrompt = PromptBuilder.renderString(userTemplate.getContent(), params);
        if (StrUtil.isBlank(userPrompt)) {
            log.warn("任务{} 领导相关检查未生成提示词内容", jobEntity.getId());
            return;
        }
        // 调用双消息方法
		String aiResponse = assistantService
				.chat(systemTemplate.getContent() + PROOFREAD_ANCHOR_OUTPUT_INSTRUCTION, userPrompt)
				.doOnError(error -> log.error("任务{} 领导相关检查AI调用失败", jobEntity.getId(), error))
                .collectList()
                .map(list -> String.join(StrUtil.EMPTY, list))
                .block();
		List<AiProofreadCheckJobResultEntity> leaderResults = parseResult(aiResponse, jobEntity.getId(), preparedContent);
        if (CollUtil.isEmpty(leaderResults)) {
            return;
        }
        for (AiProofreadCheckJobResultEntity result : leaderResults) {
            result.setCategory(LEADER_RESULT_CATEGORY);
        }
        resultCollector.addAll(leaderResults);
    }

    /**
     * 加载用户的领导人清单
     * <p>
     * 查询指定用户创建的所有领导人记录,按排序字段和ID排序。
     * </p>
     *
     * @param username 用户名
     * @return 领导人实体列表;如果用户名为空或没有数据返回空列表
     */
    private List<AiProofreadCheckLeaderEntity> loadLeaderList(String username) {
        if (StrUtil.isBlank(username)) {
            return Collections.emptyList();
        }
        return aiProofreadCheckLeaderService.lambdaQuery()
                .eq(AiProofreadCheckLeaderEntity::getCreateBy, username)
                .orderByDesc(AiProofreadCheckLeaderEntity::getLeaderSort)
                .orderByAsc(AiProofreadCheckLeaderEntity::getId)
                .list();
    }

    /**
     * 将领导人清单转换为文本格式
     * <p>
     * 用于嵌入到提示词中,让AI了解需要检查的领导人信息。
     * </p>
     *
     * <p>格式示例：</p>
     * <pre>
     * 1、姓名：张三；职务：总经理；排序：1
     * 2、姓名：李四；职务：副总经理；排序：2
     * </pre>
     *
     * @param leaderList 领导人清单
     * @return 文本格式的领导人清单;如果列表为空返回空字符串
     */
    private String buildLeaderTableText(List<AiProofreadCheckLeaderEntity> leaderList) {
        if (CollUtil.isEmpty(leaderList)) {
            return StrUtil.EMPTY;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < leaderList.size(); i++) {
            AiProofreadCheckLeaderEntity leader = leaderList.get(i);
            if (i > 0) {
                builder.append('\n');
            }
            String sortValue = leader.getLeaderSort() == null ? "-" : leader.getLeaderSort().toString();
            builder.append(i + 1)
                    .append("、姓名：")
                    .append(StrUtil.blankToDefault(leader.getName(), "未填写"))
                    .append("；职务：")
                    .append(StrUtil.blankToDefault(leader.getLeaderPosition(), "未填写"))
                    .append("；排序：")
                    .append(sortValue);
        }
        return builder.toString();
    }

    /**
     * 批量删除校对任务及其关联数据
     * <p>
     * 级联删除任务记录、校对结果、文件内容等关联数据。
     * 所有表都使用软删除,数据不会真正删除。
     * </p>
     *
     * @param list 任务ID列表
     * @return 是否删除成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean removeBatchByIds(Collection<?> list) {
        if (CollUtil.isEmpty(list)) {
            return true;
        }

        List<Long> jobIds = list.stream()
                .map(id -> Long.valueOf(id.toString()))
                .collect(Collectors.toList());

        // 1. 删除关联的校对结果
        aiProofreadCheckJobResultService.lambdaUpdate()
                .in(AiProofreadCheckJobResultEntity::getJobId, jobIds)
                .remove();

        // 2. 删除关联的文件内容
        aiProofreadCheckFileContentService.lambdaUpdate()
                .in(AiProofreadCheckFileContentEntity::getJobId, jobIds)
                .remove();

        // 3. 删除主表记录
        return super.removeBatchByIds(list);
    }
}
