package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ChatTypeEnums;
import com.shiwensoft.frame.aigc.constant.LLMUseStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageContext;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.aigc.support.provider.ChatMemoryAdvisorProvider;
import com.shiwensoft.frame.aigc.support.rule.ChatRule;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.util.WebUtils;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;
import org.springframework.ai.session.SessionService;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static com.shiwensoft.frame.aigc.constant.AiChatConstants.CHANNEL_ILINK;
import static com.shiwensoft.frame.aigc.constant.AiChatConstants.CHAT_RULE_ILINK_BOT;
import static com.shiwensoft.frame.aigc.constant.AiChatConstants.END_MSG;

/**
 * AI聊天服务实现类
 * <p>
 * 处理用户与AI的对话请求 支持多种聊天类型和规则引擎 集成会话记忆管理和安全验证
 *
 * @author frame
 * @date 2024/3/20
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatServiceImpl implements ChatService {

	/**
	 * 聊天流程链ID
	 */
	public static final String CHAT_CHAIN_ID = "chat";

	/**
	 * 流程执行器（可选） 用于执行复杂的聊天流程
	 */
	private final Optional<FlowExecutor> flowExecutorOptional;

	/**
	 * 聊天规则映射 根据不同聊天类型选择处理规则
	 */
	private final Map<String, ChatRule> chatRuleMap;

	/**
	 * 数据集数据访问层
	 */
	private final AiDatasetMapper datasetMapper;

	/**
	 * 聊天记录数据访问层
	 */
	private final AiChatRecordMapper recordMapper;

	/**
	 * LangChain4j聊天记忆提供者
	 */
	private final ChatMemoryAdvisorProvider chatMemoryProvider;

	/**
	 * Spring AI 会话服务
	 */
	private final SessionService sessionService;

	/**
	 * Skill 超级模式会话缓存清理器。
	 */
	private final AgentExecutionFacade agentExecutionFacade;

	/**
	 * mem0 长期记忆服务
	 */
	private final Mem0MemoryService mem0MemoryService;

	/**
	 * 保存聊天连接参数
	 * <p>
	 * 创建聊天记录并进行安全验证 区分内部和外部调用，外部调用需验证访问密码
	 * @param chatMessageDTO 包含聊天内容和配置的消息体
	 * @return 包含记录ID的响应，失败时返回错误信息
	 */
	@Override
	public R<String> saveConnectionParams(ChatMessageDTO chatMessageDTO) {
		if (chatMessageDTO.getDatasetIds() != null && SecurityUtils.getUser() == null) {
			for (Long id : chatMessageDTO.getDatasetIds()) {
				AiDatasetEntity dataset = datasetMapper.selectById(id);
				if (dataset == null || !YesNoEnum.YES.getCode().equals(dataset.getPublicFlag())
						|| StrUtil.isNotBlank(dataset.getPublicPassword())
								&& !dataset.getPublicPassword().equals(chatMessageDTO.getAccessKey())) {
					return R.failed("联合检索中存在无权访问的知识库");
				}
			}
		}
		Long tenantId = TenantContextHolder.getTenantId();
		AiChatRecordEntity recordEntity = buildRecord(chatMessageDTO, tenantId);
		if (Objects.nonNull(chatMessageDTO.getExtDetails())) {
			ChatMessageDTO.ExtDetails extDetails = chatMessageDTO.getExtDetails();
			extDetails.setVisibilitySubject(null);
			extDetails.setAccessToken(SecurityUtils.getToken());
			extDetails.setTenantId(tenantId);
			recordEntity.setExtDetails(JSONUtil.toJsonPrettyStr(extDetails));
		}

		if (Objects.nonNull(SecurityUtils.getUser())) {
			// 内部用户调用
			chatMessageDTO.setInner(true);
			recordEntity.setInnerFlag(YesNoEnum.YES.getCode());
			recordEntity.setUsername(SecurityUtils.getUser().getUsername());
		}
		else {
			// 外部调用，记录IP和用户代理
			HttpServletRequest request = WebUtils.getRequest();
			if (Objects.nonNull(request)) {
				recordEntity.setIp(JakartaServletUtil.getClientIP(request));
				recordEntity.setUserAgent(request.getHeader(HttpHeaders.USER_AGENT));
			}
			// 基于IP+USER-AGENT生成唯一标识
			recordEntity.setUsername(SecureUtil
				.md5(StrUtil.nullToEmpty(recordEntity.getIp()) + StrUtil.nullToEmpty(recordEntity.getUserAgent())));
		}

		recordMapper.insert(recordEntity);

		// 内部调用直接返回记录ID
		if (chatMessageDTO.isInner()) {
			return R.ok(recordEntity.getRecordId().toString());
		}

		// 外部调用需要进行安全校验
		AiDatasetEntity aiDatasetEntity = datasetMapper.selectById(chatMessageDTO.getDatasetId());
		if (Objects.isNull(aiDatasetEntity)) {
			return R.ok(recordEntity.getRecordId().toString());
		}

		// 验证公开知识库的访问密码
		if (YesNoEnum.YES.getCode().equals(aiDatasetEntity.getPublicFlag())
				&& StrUtil.isNotBlank(aiDatasetEntity.getPublicPassword())) {
			if (!aiDatasetEntity.getPublicPassword().equals(chatMessageDTO.getAccessKey())) {
				return R.failed("此知识库为私有知识库，请先输入【访问密码】");
			}
		}

		return R.ok(recordEntity.getRecordId().toString());
	}

	/**
	 * 保存内部会话连接参数
	 * @param chatMessageDTO 聊天消息配置对象，包含会话参数和初始消息
	 * @param userId PIGX 用户 ID
	 * @param username PIGX 用户名
	 * @param tenantId 租户 ID
	 * @return 包含记录ID的响应
	 */
	@Override
	public R<Long> saveInternalConnectionParams(ChatMessageDTO chatMessageDTO, Long userId, String username,
			Long tenantId) {
		chatMessageDTO.setInner(true);
		chatMessageDTO.setTenantId(tenantId);
		if (Objects.isNull(chatMessageDTO.getExtDetails())) {
			chatMessageDTO.setExtDetails(new ChatMessageDTO.ExtDetails());
		}
		chatMessageDTO.getExtDetails().setUserId(userId);
		chatMessageDTO.getExtDetails().setTenantId(tenantId);

		AiChatRecordEntity recordEntity = buildRecord(chatMessageDTO, tenantId);
		recordEntity.setInnerFlag(YesNoEnum.YES.getCode());
		recordEntity.setUsername(username);
		recordEntity.setExtDetails(JSONUtil.toJsonPrettyStr(chatMessageDTO.getExtDetails()));
		recordMapper.insert(recordEntity);
		return R.ok(recordEntity.getRecordId());
	}

	private AiChatRecordEntity buildRecord(ChatMessageDTO chatMessageDTO, Long tenantId) {
		if (chatMessageDTO.getDatasetIds() != null) {
			if (!chatMessageDTO.isDatasetSelectionValid()) {
				throw new IllegalArgumentException("datasetIds 必须为非空正整数列表，且不能同时指定 datasetId");
			}
			chatMessageDTO.setDatasetIds(chatMessageDTO.getDatasetIds().stream().distinct().toList());
			if (chatMessageDTO.getExtDetails() == null) {
				chatMessageDTO.setExtDetails(new ChatMessageDTO.ExtDetails());
			}
			chatMessageDTO.getExtDetails().setDatasetIds(chatMessageDTO.getDatasetIds());
			// 单值列保留首库用于现有路由，完整范围通过 extDetails 保存。
			chatMessageDTO.setDatasetId(chatMessageDTO.getDatasetIds().get(0));
		}
		else if (chatMessageDTO.getExtDetails() != null) {
			chatMessageDTO.getExtDetails().setDatasetIds(null);
		}
		AiChatRecordEntity recordEntity = new AiChatRecordEntity();
		recordEntity.setQuestionText(chatMessageDTO.getContent());
		recordEntity.setConversationId(chatMessageDTO.getConversationId());
		recordEntity.setDatasetId(chatMessageDTO.getDatasetId());
		recordEntity.setLlmFlag(LLMUseStatusEnums.UNUSE.getStatus());
		recordEntity.setInnerFlag(YesNoEnum.NO.getCode());
		recordEntity.setStandardFlag(YesNoEnum.NO.getCode());
		recordEntity.setSuitability(YesNoEnum.NO.getCode());
		recordEntity.setModelName(chatMessageDTO.getModelName());
		recordEntity.setTenantId(tenantId);
		recordEntity.setWebsearchFlag(YesNoEnum.getCode(chatMessageDTO.isWebsearch()));
		return recordEntity;
	}

	/**
	 * 清除会话记忆
	 * <p>
	 * 清除指定会话的聊天历史记忆 同时清除LangChain4j和Spring AI的记忆存储
	 * @param id 会话标识符
	 * @return 清除成功返回true
	 */
	@Override
	public boolean clearMemory(String id) {
		// 清除所有与该会话关联的 LangChain4j 记忆（包含 AI Flow 节点带前缀的 key）
		chatMemoryProvider.clearByConversationId(id);

		sessionService.delete(id);
		// 清除超级模式下的 A2A Agent 内存会话和工作区
		agentExecutionFacade.removeConversation(id);
		return true;
	}

	/**
	 * 处理聊天请求
	 * <p>
	 * 根据记录ID获取聊天信息并处理 支持规则引擎进行风险控制 返回响应流式结果
	 * @param key 聊天记录ID
	 * @return AI响应消息的响应流
	 */
	@Override
	public Flux<AiMessageResultDTO> chatList(Long key) {
		AiChatRecordEntity recordEntity = recordMapper.selectById(key);
		if (Objects.isNull(recordEntity)) {
			return Flux.just(new AiMessageResultDTO("链接已失效"), new AiMessageResultDTO(END_MSG));
		}

		ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
		chatMessageDTO.setMessageKey(key);
		chatMessageDTO.setTenantId(recordEntity.getTenantId());
		chatMessageDTO.setModelName(recordEntity.getModelName());
		chatMessageDTO.setContent(recordEntity.getQuestionText());
		chatMessageDTO.setConversationId(recordEntity.getConversationId());
		chatMessageDTO.setDatasetId(recordEntity.getDatasetId());
		chatMessageDTO.setWebsearch(YesNoEnum.YES.getCode().equals(recordEntity.getWebsearchFlag()));
		chatMessageDTO.setInner(YesNoEnum.YES.getCode().equals(recordEntity.getInnerFlag()));
		if (Objects.nonNull(recordEntity.getExtDetails())) {
			ChatMessageDTO.ExtDetails extDetails = JSONUtil.toBean(recordEntity.getExtDetails(),
					ChatMessageDTO.ExtDetails.class);
			if (Objects.nonNull(SecurityUtils.getUser())) {
				extDetails.setUserId(SecurityUtils.getUser().getId());
			}
			chatMessageDTO.setExtDetails(extDetails);
			chatMessageDTO.setDatasetIds(extDetails.getDatasetIds());
		}

		// 如果开启了规则引擎，先进行风险检测
		if (flowExecutorOptional.isPresent()) {
			Flux<AiMessageResultDTO> aiMessageResultDTO = flowRisk(chatMessageDTO, recordEntity.getUsername());
			if (aiMessageResultDTO != null)
				return aiMessageResultDTO.concatWithValues(new AiMessageResultDTO(END_MSG));
		}

		// 根据聊天来源和类型选择对应的处理规则
		String chatRuleType = resolveChatRuleType(chatMessageDTO);
		ChatMessageContextHolder.set(chatMessageDTO);
		StringBuilder assistantAnswer = new StringBuilder();
		return chatRuleMap.get(chatRuleType).process(chatMessageDTO).map(aiMessageResultDTO -> {
			aiMessageResultDTO.setMessageKey(key.toString());
			if (StrUtil.isNotBlank(aiMessageResultDTO.getMessage())) {
				assistantAnswer.append(aiMessageResultDTO.getMessage());
			}
			return aiMessageResultDTO;
		})
			.doOnComplete(() -> mem0MemoryService.remember(chatMessageDTO, assistantAnswer.toString()))
			.concatWithValues(new AiMessageResultDTO(END_MSG));
	}

	private String resolveChatRuleType(ChatMessageDTO chatMessageDTO) {
		if (isIlinkBotChannel(chatMessageDTO)) {
			return CHAT_RULE_ILINK_BOT;
		}
		return ChatTypeEnums.fromCode(chatMessageDTO.getDatasetId()).getType();
	}

	private boolean isIlinkBotChannel(ChatMessageDTO chatMessageDTO) {
		if (Objects.isNull(chatMessageDTO) || Objects.isNull(chatMessageDTO.getExtDetails())) {
			return false;
		}
		return CHANNEL_ILINK.equals(chatMessageDTO.getExtDetails().getChannel());
	}

	/**
	 * 执行流程风险检测
	 * <p>
	 * 使用LiteFlow规则引擎进行风险评估 检测敏感内容和异常请求
	 * @param chatMessageDTO 聊天消息
	 * @param recordUsername 服务端记录的用户名，仅用于可信内部身份
	 * @return 风险检测结果，无风险时返回null
	 */
	private @Nullable Flux<AiMessageResultDTO> flowRisk(ChatMessageDTO chatMessageDTO, String recordUsername) {
		AiDatasetEntity aiDatasetEntity = datasetMapper.selectById(chatMessageDTO.getDatasetId());
		ChatMessageContext content = new ChatMessageContext();
		content.setChatMessageDTO(chatMessageDTO);
		content.setAiDataset(aiDatasetEntity);
		HttpServletRequest request = WebUtils.getRequest();
		if (Objects.nonNull(request)) {
			content.setIp(JakartaServletUtil.getClientIP(request));
		}

		if (Objects.nonNull(SecurityUtils.getUser())) {
			content.setUsername(SecurityUtils.getUser().getUsername());
			content.setUserId(SecurityUtils.getUser().getId());
		}
		else if (Objects.nonNull(chatMessageDTO.getExtDetails())) {
			content.setUserId(chatMessageDTO.getExtDetails().getUserId());
			var details = chatMessageDTO.getExtDetails();
			var subject = details.getVisibilitySubject();
			if (Objects.nonNull(subject)) {
				if (!chatMessageDTO.isInner() || Objects.isNull(subject.userId())
						|| !Objects.equals(subject.userId(), details.getUserId())
						|| !Objects.equals(TenantContextHolder.getTenantId(), chatMessageDTO.getTenantId())
						|| !Objects.equals(chatMessageDTO.getTenantId(), details.getTenantId())
						|| StrUtil.isBlank(recordUsername)) {
					throw new IllegalStateException("内部聊天身份与租户不一致");
				}
				content.setRiskSubject(subject);
				content.setUsername(recordUsername);
			}
		}

		LiteflowResponse response = flowExecutorOptional.get().execute2Resp(CHAT_CHAIN_ID, null, content);
		if (!response.isSuccess()) {
			log.error("聊天风控执行失败，拒绝继续调用模型", response.getCause());
			AiMessageResultDTO error = new AiMessageResultDTO();
			error.setMessage("聊天风控暂不可用，请稍后重试");
			return Flux.just(error);
		}
		ChatMessageContext result = response.getContextBean(ChatMessageContext.class);
		if (Objects.isNull(result.getMessageResultDTO())) {
			AiMessageResultDTO aiMessageResultDTO = new AiMessageResultDTO();
			if (StrUtil.isNotBlank(result.getErrorMessage())) {
				aiMessageResultDTO.setMessage(result.getErrorMessage());
				return Flux.just(aiMessageResultDTO);
			}
		}
		return null;
	}

}
