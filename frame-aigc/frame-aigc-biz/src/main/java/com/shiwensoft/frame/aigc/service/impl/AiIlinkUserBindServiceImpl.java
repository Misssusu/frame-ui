package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.mapper.AiIlinkUserBindMapper;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.aigc.support.ilink.ILinkBindSessionCache;
import com.shiwensoft.frame.aigc.support.ilink.ILinkStatusConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * iLink 用户绑定服务实现。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiIlinkUserBindServiceImpl extends ServiceImpl<AiIlinkUserBindMapper, AiIlinkUserBindEntity>
        implements AiIlinkUserBindService {

    private final ILinkBindSessionCache bindSessionCache;

    @Override
    public AiIlinkUserBindEntity getEnabledBind(AiIlinkUserBindEntity session, String ilinkUserId) {
        if (invalidSession(session) || StrUtil.isBlank(ilinkUserId)) {
            return null;
        }
        List<AiIlinkUserBindEntity> binds = TenantBroker.noneAs(() -> baseMapper.selectList(
                enabledLoggedInSessionQuery(session)
                        .eq(AiIlinkUserBindEntity::getIlinkUserId, ilinkUserId)
                        .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND)));
        return uniqueOrNull(binds, session.getBotId(), ilinkUserId);
    }

    private AiIlinkUserBindEntity uniqueOrNull(List<AiIlinkUserBindEntity> binds, String botId, String ilinkUserId) {
        if (CollUtil.isEmpty(binds)) {
            return null;
        }
        if (binds.size() > 1) {
            log.error("iLink 用户绑定不唯一 botId={}, ilinkUserId={}, size={}", botId, ilinkUserId, binds.size());
            return null;
        }
        return binds.get(0);
    }

    @Override
    public List<AiIlinkUserBindEntity> listActiveBotSessions() {
        List<AiIlinkUserBindEntity> rows = TenantBroker.noneAs(() -> baseMapper.selectList(
                Wrappers.<AiIlinkUserBindEntity>lambdaQuery()
                        .eq(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_LOGGED_IN)
                        .isNotNull(AiIlinkUserBindEntity::getBotToken)
                        .isNotNull(AiIlinkUserBindEntity::getBaseUrl)
                        .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode())));
        Map<String, AiIlinkUserBindEntity> sessions = new LinkedHashMap<>();
        for (AiIlinkUserBindEntity row : rows) {
            if (StrUtil.hasBlank(row.getBotId(), row.getBotToken(), row.getBaseUrl())) {
                continue;
            }
            String key = row.getTenantId() + StrUtil.COLON + row.getBotId() + StrUtil.COLON + row.getBotToken();
            sessions.putIfAbsent(key, row);
        }
        return CollUtil.newArrayList(sessions.values());
    }

    @Override
    public AiIlinkUserBindEntity getByScene(String scene) {
        if (StrUtil.isBlank(scene)) {
            return null;
        }
        return getOne(Wrappers.<AiIlinkUserBindEntity>lambdaQuery()
                .eq(AiIlinkUserBindEntity::getBindScene, scene)
                .in(AiIlinkUserBindEntity::getBindStatus,
                        ILinkStatusConstants.BIND_WAIT_SCAN,
                        ILinkStatusConstants.BIND_WAIT_MESSAGE,
                        ILinkStatusConstants.BIND_BOUND,
                        ILinkStatusConstants.BIND_EXPIRED)
                .in(AiIlinkUserBindEntity::getBotLoginStatus,
                        ILinkStatusConstants.BOT_WAIT_SCAN,
                        ILinkStatusConstants.BOT_LOGGED_IN,
                        ILinkStatusConstants.BOT_EXPIRED)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode()), false);
    }

    @Override
    public AiIlinkUserBindEntity getWaitingMessageBind(AiIlinkUserBindEntity session) {
        List<AiIlinkUserBindEntity> waits = listWaitingMessageBinds(session);
        if (CollUtil.isEmpty(waits)) {
            return null;
        }
        if (waits.size() > 1) {
            log.error("iLink 等待绑定记录不唯一 tenantId={}, botId={}, size={}", session.getTenantId(),
                    session.getBotId(), waits.size());
            return null;
        }
        return waits.get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markLoginSuccess(Long id, LoginContext context) {
        if (id == null || context == null) {
            return;
        }
        if (StrUtil.isBlank(context.getUserId())) {
            markLoginSuccessWaitingMessage(id, context);
            return;
        }
        AiIlinkUserBindEntity waiting = bindSessionCache.getById(id);
        boolean cached = Objects.nonNull(waiting);
        if (Objects.isNull(waiting)) {
            waiting = TenantBroker.noneAs(() -> getById(id));
        }
        if (waiting == null) {
            return;
        }
        fillLoginSuccess(waiting, context);
        List<AiIlinkUserBindEntity> existingBinds = listBoundBinds(waiting, waiting.getIlinkUserId());
        if (existingBinds.size() > 1) {
            log.error("iLink 已绑定记录不唯一 tenantId={}, botId={}, ilinkUserId={}, size={}",
                    waiting.getTenantId(), waiting.getBotId(), waiting.getIlinkUserId(), existingBinds.size());
            return;
        }
        AiIlinkUserBindEntity existing = CollUtil.isEmpty(existingBinds) ? null : existingBinds.get(0);
        if (existing != null && !Objects.equals(existing.getId(), waiting.getId())
                && !releaseExistingBind(existing, waiting)) {
            throw new IllegalStateException("释放 iLink 旧绑定失败");
        }
        if (cached) {
            AiIlinkUserBindEntity bindToSave = waiting;
            boolean saved = TenantBroker.noneAs(() -> save(bindToSave));
            if (!saved) {
                throw new IllegalStateException("保存 iLink 登录绑定失败");
            }
            bindSessionCache.delete(bindToSave);
            return;
        }
        AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
        fillLoginSuccess(entity, context);
        TenantBroker.noneAs(() -> update(entity, Wrappers.<AiIlinkUserBindEntity>lambdaUpdate()
                .eq(AiIlinkUserBindEntity::getId, id)
                .in(AiIlinkUserBindEntity::getBindStatus,
                        ILinkStatusConstants.BIND_WAIT_SCAN,
                        ILinkStatusConstants.BIND_WAIT_MESSAGE,
                        ILinkStatusConstants.BIND_BOUND)
                .ne(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_DISABLED)));
    }

    private void markLoginSuccessWaitingMessage(Long id, LoginContext context) {
        AiIlinkUserBindEntity waiting = bindSessionCache.getById(id);
        boolean cached = Objects.nonNull(waiting);
        if (Objects.isNull(waiting)) {
            waiting = new AiIlinkUserBindEntity();
            waiting.setId(id);
        }
        fillLoginWaitingMessage(waiting, context);
        if (cached) {
            AiIlinkUserBindEntity bindToSave = waiting;
            boolean saved = TenantBroker.noneAs(() -> save(bindToSave));
            if (!saved) {
                throw new IllegalStateException("保存 iLink 登录会话失败");
            }
            bindSessionCache.delete(bindToSave);
            return;
        }
        AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
        entity.setId(id);
        fillLoginWaitingMessage(entity, context);
        TenantBroker.noneAs(() -> updateById(entity));
    }

    private void fillLoginSuccess(AiIlinkUserBindEntity entity, LoginContext context) {
        fillLoginWaitingMessage(entity, context);
        entity.setIlinkUserId(context.getUserId());
        entity.setBindStatus(ILinkStatusConstants.BIND_BOUND);
    }

    private void fillLoginWaitingMessage(AiIlinkUserBindEntity entity, LoginContext context) {
        entity.setBotToken(context.getBotToken());
        entity.setBotUserId(context.getUserId());
        entity.setBotId(context.getBotId());
        entity.setBaseUrl(context.getBaseUrl());
        entity.setBotLoginStatus(ILinkStatusConstants.BOT_LOGGED_IN);
        entity.setBindStatus(ILinkStatusConstants.BIND_WAIT_MESSAGE);
        entity.setLoginTime(LocalDateTime.now());
    }

    @Override
    public void markLoginExpired(AiIlinkUserBindEntity session) {
        if (invalidSession(session)) {
            return;
        }
        AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
        entity.setBotLoginStatus(ILinkStatusConstants.BOT_EXPIRED);
        TenantBroker.noneAs(() -> update(entity, sessionUpdate(session)
                .eq(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_LOGGED_IN)));
    }

    @Override
    public void updatePollCursor(AiIlinkUserBindEntity session, String pollCursor) {
        if (invalidSession(session) || StrUtil.isBlank(pollCursor)) {
            return;
        }
        AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
        entity.setPollCursor(pollCursor);
        TenantBroker.noneAs(() -> update(entity, loggedInSessionUpdate(session)));
    }

    @Override
    public void updateMessageContext(AiIlinkUserBindEntity session, String ilinkUserId, WeixinMessage message) {
        if (invalidSession(session) || StrUtil.isBlank(ilinkUserId) || message == null) {
            return;
        }
        AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
        entity.setLatestContextToken(message.getContext_token());
        entity.setLastMessageId(message.getMessage_id());
        entity.setLastMessageTime(toMessageTime(message.getCreate_time_ms()));
        TenantBroker.noneAs(() -> update(entity, enabledLoggedInSessionUpdate(session)
                .eq(AiIlinkUserBindEntity::getIlinkUserId, ilinkUserId)
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiIlinkUserBindEntity bindFromMessage(AiIlinkUserBindEntity session, String ilinkUserId,
            WeixinMessage message) {
        if (invalidSession(session) || StrUtil.isBlank(ilinkUserId) || message == null) {
            return null;
        }
        AiIlinkUserBindEntity waiting = getWaitingMessageBind(session);
        if (waiting == null) {
            return null;
        }
        List<AiIlinkUserBindEntity> existingBinds = listBoundBinds(session, ilinkUserId);
        if (existingBinds.size() > 1) {
            log.error("iLink 已绑定记录不唯一 tenantId={}, botId={}, ilinkUserId={}, size={}",
                    session.getTenantId(), session.getBotId(), ilinkUserId, existingBinds.size());
            return null;
        }
        AiIlinkUserBindEntity existing = CollUtil.isEmpty(existingBinds) ? null : existingBinds.get(0);
        if (existing != null && !Objects.equals(existing.getId(), waiting.getId())
                && !releaseExistingBind(existing, waiting)) {
            throw new IllegalStateException("释放 iLink 旧绑定失败");
        }
        waiting.setBotId(session.getBotId());
        waiting.setIlinkUserId(ilinkUserId);
        waiting.setBotToken(session.getBotToken());
        waiting.setBotUserId(session.getBotUserId());
        waiting.setBaseUrl(session.getBaseUrl());
        waiting.setPollCursor(session.getPollCursor());
        waiting.setLatestContextToken(message.getContext_token());
        waiting.setLastMessageId(message.getMessage_id());
        waiting.setLastMessageTime(toMessageTime(message.getCreate_time_ms()));
        waiting.setBindStatus(ILinkStatusConstants.BIND_BOUND);
        waiting.setBotLoginStatus(ILinkStatusConstants.BOT_LOGGED_IN);
        waiting.setEnabled(YesNoEnum.YES.getCode());
        waiting.setRemark(StrUtil.format("扫码绑定知识库 {}", waiting.getDefaultDatasetId()));
        if (!bindWaitingMessage(waiting, session)) {
            throw new IllegalStateException("完成 iLink 绑定失败");
        }
        return waiting;
    }

    private LocalDateTime toMessageTime(Long createTimeMs) {
        if (createTimeMs == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(createTimeMs), ZoneId.systemDefault());
    }

    private boolean invalidSession(AiIlinkUserBindEntity session) {
        return session == null || session.getTenantId() == null
                || StrUtil.hasBlank(session.getBotId(), session.getBotToken());
    }

    private LambdaQueryWrapper<AiIlinkUserBindEntity> sessionQuery(AiIlinkUserBindEntity session) {
        return Wrappers.<AiIlinkUserBindEntity>lambdaQuery()
                .eq(AiIlinkUserBindEntity::getTenantId, session.getTenantId())
                .eq(AiIlinkUserBindEntity::getBotId, session.getBotId())
                .eq(AiIlinkUserBindEntity::getBotToken, session.getBotToken());
    }

    private LambdaQueryWrapper<AiIlinkUserBindEntity> enabledLoggedInSessionQuery(AiIlinkUserBindEntity session) {
        return sessionQuery(session)
                .eq(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_LOGGED_IN)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode());
    }

    private LambdaUpdateWrapper<AiIlinkUserBindEntity> sessionUpdate(AiIlinkUserBindEntity session) {
        return Wrappers.<AiIlinkUserBindEntity>lambdaUpdate()
                .eq(AiIlinkUserBindEntity::getTenantId, session.getTenantId())
                .eq(AiIlinkUserBindEntity::getBotId, session.getBotId())
                .eq(AiIlinkUserBindEntity::getBotToken, session.getBotToken());
    }

    private LambdaUpdateWrapper<AiIlinkUserBindEntity> loggedInSessionUpdate(AiIlinkUserBindEntity session) {
        return sessionUpdate(session)
                .eq(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_LOGGED_IN);
    }

    private LambdaUpdateWrapper<AiIlinkUserBindEntity> enabledLoggedInSessionUpdate(AiIlinkUserBindEntity session) {
        return loggedInSessionUpdate(session)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode());
    }

    private List<AiIlinkUserBindEntity> listWaitingMessageBinds(AiIlinkUserBindEntity session) {
        if (invalidSession(session)) {
            return CollUtil.newArrayList();
        }
        return TenantBroker.noneAs(() -> baseMapper.selectList(enabledLoggedInSessionQuery(session)
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_WAIT_MESSAGE)
                .orderByDesc(AiIlinkUserBindEntity::getCreateTime)));
    }

    private List<AiIlinkUserBindEntity> listBoundBinds(AiIlinkUserBindEntity session, String ilinkUserId) {
        if (invalidSession(session) || StrUtil.isBlank(ilinkUserId)) {
            return CollUtil.newArrayList();
        }
        return TenantBroker.noneAs(() -> baseMapper.selectList(Wrappers.<AiIlinkUserBindEntity>lambdaQuery()
                .eq(AiIlinkUserBindEntity::getTenantId, session.getTenantId())
                .eq(AiIlinkUserBindEntity::getBotId, session.getBotId())
                .eq(AiIlinkUserBindEntity::getIlinkUserId, ilinkUserId)
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode())));
    }

    private boolean bindWaitingMessage(AiIlinkUserBindEntity waiting, AiIlinkUserBindEntity session) {
        if (waiting == null || waiting.getId() == null || waiting.getTenantId() == null || invalidSession(session)) {
            return false;
        }
        return TenantBroker.noneAs(() -> update(waiting, enabledLoggedInSessionUpdate(session)
                .eq(AiIlinkUserBindEntity::getId, waiting.getId())
                .eq(AiIlinkUserBindEntity::getTenantId, waiting.getTenantId())
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_WAIT_MESSAGE)));
    }

    private boolean releaseExistingBind(AiIlinkUserBindEntity existing, AiIlinkUserBindEntity waiting) {
        if (existing == null || existing.getId() == null || existing.getTenantId() == null) {
            return false;
        }
        return TenantBroker.noneAs(() -> update(Wrappers.<AiIlinkUserBindEntity>lambdaUpdate()
                .set(AiIlinkUserBindEntity::getEnabled, YesNoEnum.NO.getCode())
                .set(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_DISABLED)
                .set(AiIlinkUserBindEntity::getIlinkUserId, null)
                .set(AiIlinkUserBindEntity::getRemark, StrUtil.format("重新绑定到场景 {}", waiting.getBindScene()))
                .eq(AiIlinkUserBindEntity::getId, existing.getId())
                .eq(AiIlinkUserBindEntity::getTenantId, existing.getTenantId())
                .eq(AiIlinkUserBindEntity::getBotId, existing.getBotId())
                .eq(AiIlinkUserBindEntity::getIlinkUserId, existing.getIlinkUserId())
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode())));
    }

    @Override
    public boolean save(AiIlinkUserBindEntity entity) {
        entity.setEnabled(StrUtil.blankToDefault(entity.getEnabled(), YesNoEnum.YES.getCode()));
        return super.save(entity);
    }

}
