package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.github.wechat.ilink.sdk.ILinkClient;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * iLink 主动消息推送服务。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ILinkMessagePushService {

    private final AiIlinkUserBindService bindService;

    private final ILinkClientManager clientManager;

    /**
     * 向指定绑定用户主动推送一条文本消息。
     * @param bindId 绑定记录 ID
     * @param content 推送文本内容
     * @return 操作结果文案；前置校验不通过或登录失效、发送异常时返回对应原因
     */
    public String sendToBind(Long bindId, String content) {
        AiIlinkUserBindEntity bind = bindId == null ? null : bindService.getById(bindId);
        String rejectReason = validate(bind, content);
        if (StrUtil.isNotBlank(rejectReason)) {
            return rejectReason;
        }
        try {
            ILinkClient client = clientManager.getOrCreate(bind);
            client.sendTextWithTyping(bind.getIlinkUserId(), content, 0L);
            return "发送成功";
        } catch (Exception exception) {
            if (ILinkExceptions.isLoginExpired(exception)) {
                markLoginExpired(bind);
                return "iLink Token 已失效，请重新扫码绑定";
            }
            log.error("iLink 主动推送失败 bindId={}", bindId(bind), exception);
            return "iLink 消息发送失败，请稍后重试";
        }
    }

    private String validate(AiIlinkUserBindEntity bind, String content) {
        if (bind == null || !YesNoEnum.YES.getCode().equals(bind.getEnabled())) {
            return "绑定不存在或已停用";
        }
        if (StrUtil.isBlank(content)) {
            return "推送内容不能为空";
        }
        if (!ILinkStatusConstants.BIND_BOUND.equals(bind.getBindStatus())) {
            return "微信用户未完成绑定";
        }
        if (!ILinkStatusConstants.BOT_LOGGED_IN.equals(bind.getBotLoginStatus())) {
            return "iLink Bot 未登录";
        }
        if (Objects.isNull(bind.getTenantId())
                || StrUtil.hasBlank(bind.getBotId(), bind.getBotToken(), bind.getBotUserId(), bind.getBaseUrl(),
                        bind.getIlinkUserId())) {
            return "iLink 登录态不完整";
        }
        if (StrUtil.isBlank(bind.getLatestContextToken())) {
            return "等待用户先向 Bot 发送消息后再推送";
        }
        return StrUtil.EMPTY;
    }

    private void markLoginExpired(AiIlinkUserBindEntity bind) {
        try {
            bindService.markLoginExpired(bind);
        } catch (Exception exception) {
            log.error("iLink 主动推送登录过期状态更新失败 bindId={}", bindId(bind), exception);
        } finally {
            clientManager.closeSession(bind);
        }
    }

    private Long bindId(AiIlinkUserBindEntity bind) {
        return bind == null ? null : bind.getId();
    }

}
