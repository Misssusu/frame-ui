package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.AiChatConstants;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * iLink 知识库聊天编排服务。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ILinkKnowledgeChatService {

	private static final String MSG_UNBOUND = "当前微信用户未绑定 PIGX 账号，请联系管理员绑定";

	private static final String MSG_NO_DATASET = "当前账号未配置可访问知识库，请联系管理员配置";

	private static final String MSG_ERROR = "知识库暂时无法回答，请稍后重试";

	private static final Duration CHAT_TIMEOUT = Duration.ofMinutes(2);

	private final AiIlinkUserBindService bindService;

	private final ChatService chatService;

	private final VisibilitySubjectResolver subjectResolver;

	private final AiDatasetService datasetService;

	/**
	 * 在绑定用户的租户与知识库上下文中执行一次知识库问答。
	 * @param session 当前 Bot 会话
	 * @param ilinkUserId 发起提问的 iLink 用户 ID
	 * @param text 用户提问文本
	 * @return 知识库回答；未绑定、无可访问知识库或处理异常时返回对应提示文案
	 */
	public String chat(AiIlinkUserBindEntity session, String ilinkUserId, String text) {
		AiIlinkUserBindEntity bind = bindService.getEnabledBind(session, ilinkUserId);
		if (Objects.isNull(bind)) {
			return MSG_UNBOUND;
		}
		return TenantBroker.applyAs(bind.getTenantId(), tenantId -> doChat(bind, text));
	}

	private String doChat(AiIlinkUserBindEntity bind, String text) {
		try {
			var subject = subjectResolver.forUser(bind.getUserId());
			if (Objects.isNull(bind.getDefaultDatasetId())
					|| !datasetService.canAccess(bind.getDefaultDatasetId(), subject)) {
				return MSG_NO_DATASET;
			}
			List<Long> roleIds = subject.roleIds();
			ChatMessageDTO dto = buildChatMessage(bind, text, roleIds);
			dto.getExtDetails().setVisibilitySubject(subject);
			R<Long> result = chatService.saveInternalConnectionParams(dto, bind.getUserId(), bind.getUsername(),
					bind.getTenantId());
			if (Objects.isNull(result) || !result.isOk() || Objects.isNull(result.getData())) {
				log.warn("iLink 创建聊天记录失败 result={}", result);
				return MSG_ERROR;
			}
			Long key = result.getData();
			return chatService.chatList(key)
				.filter(item -> Objects.nonNull(item) && StrUtil.isNotBlank(item.getMessage()))
				.map(AiMessageResultDTO::getMessage)
				.filter(message -> !AiChatConstants.END_MSG.equals(message))
				.collect(Collectors.joining())
				.blockOptional(CHAT_TIMEOUT)
				.filter(StrUtil::isNotBlank)
				.orElse(MSG_ERROR);
		}
		catch (Exception exception) {
			log.error("iLink 知识库聊天失败 bindId={}, datasetId={}", bind.getId(), bind.getDefaultDatasetId(), exception);
			return MSG_ERROR;
		}
	}

	private ChatMessageDTO buildChatMessage(AiIlinkUserBindEntity bind, String text, List<Long> roleIds) {
		ChatMessageDTO dto = new ChatMessageDTO();
		dto.setContent(text);
		dto.setDatasetId(bind.getDefaultDatasetId());
		dto.setConversationId(StrUtil.join(StrUtil.COLON, "ilink", bind.getTenantId(), bind.getId(), bind.getBotId(),
				bind.getIlinkUserId()));
		dto.setTenantId(bind.getTenantId());
		dto.setInner(true);
		ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
		extDetails.setTenantId(bind.getTenantId());
		extDetails.setUserId(bind.getUserId());
		extDetails.setChannel(AiChatConstants.CHANNEL_ILINK);
		extDetails.setRoleIds(List.copyOf(roleIds));
		dto.setExtDetails(extDetails);
		return dto;
	}

}
