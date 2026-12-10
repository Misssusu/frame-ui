package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * iLink Bot 扫码绑定会话服务。
 *
 * @author frame
 * @date 2026/06/16
 */
@Service
@RequiredArgsConstructor
public class ILinkBindSessionService {

    private static final long MIN_TTL_SECONDS = 60L;

    private static final int SCENE_SAVE_ATTEMPTS = 3;

    private final AiIlinkUserBindService bindService;

    private final ILinkBotLoginService loginService;

    private final ILinkBindSessionCache bindSessionCache;

    private final AiKnowledgeProperties properties;

    /**
     * 创建扫码绑定会话：缓存待扫码记录并生成 iLink 登录二维码。
     * @param datasetId 绑定的目标知识库 ID
     * @param user 当前登录用户
     * @return 绑定会话创建结果；未启用、未登录或缺少知识库时携带提示文案返回
     */
    public ILinkBindSessionCreateResponse create(Long datasetId, FrameUser user) {
        ILinkBindSessionCreateResponse response = new ILinkBindSessionCreateResponse();
        boolean enabled = properties.getIlink().isEnabled();
        response.setEnabled(enabled);
        if (!enabled) {
            response.setMessage("iLink Bot 未启用");
            return response;
        }
        if (Objects.isNull(user)) {
            response.setMessage("请先登录后再绑定 iLink Bot");
            return response;
        }
        if (Objects.isNull(datasetId)) {
            response.setMessage("知识库ID不能为空");
            return response;
        }

        long ttlSeconds = getBindSessionTtlSeconds();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expireTime = now.plusSeconds(ttlSeconds);
        AiIlinkUserBindEntity bind = new AiIlinkUserBindEntity();
        bind.setTenantId(getTenantId(user));
        bind.setUserId(user.getId());
        bind.setUsername(user.getUsername());
        bind.setDefaultDatasetId(datasetId);
        bind.setBindStatus(ILinkStatusConstants.BIND_WAIT_SCAN);
        bind.setBotLoginStatus(ILinkStatusConstants.BOT_WAIT_SCAN);
        bind.setBindExpireTime(expireTime);
        bind.setEnabled(YesNoEnum.YES.getCode());
        bind.setRemark(StrUtil.format("创建 iLink 绑定知识库 {}", datasetId));
        savePendingBind(bind, ttlSeconds);

        String qrCode;
        try {
            qrCode = loginService.createLoginQrCode(bind);
        } catch (RuntimeException | Error exception) {
            expireAndClosePending(bind, exception);
            throw exception;
        }
        if (StrUtil.isBlank(qrCode)) {
            markBindExpired(bind);
            loginService.closePending(bind.getId());
        }
        fillCreateResponse(response, bind, qrCode, ttlSeconds, expireTime);
        return response;
    }

    /**
     * 按场景值轮询绑定状态，并惰性处理已过期的待扫码/待消息会话。
     * @param scene 绑定会话场景值
     * @param user 当前登录用户，用于校验会话归属
     * @return 绑定状态；会话不存在或不属于当前用户时返回已过期状态
     */
    public ILinkBindSessionStatusResponse getStatus(String scene, FrameUser user) {
        AiIlinkUserBindEntity pendingBind = bindSessionCache.getByScene(scene);
        if (Objects.nonNull(pendingBind)) {
            return getPendingStatus(scene, user, pendingBind);
        }

        AiIlinkUserBindEntity bind = bindService.getByScene(scene);
        if (Objects.isNull(bind) || !belongsToUser(bind, user)) {
            return buildExpiredStatus(scene);
        }

        LocalDateTime now = LocalDateTime.now();
        if (Objects.nonNull(bind.getBindExpireTime()) && !bind.getBindExpireTime().isAfter(now)
                && !ILinkStatusConstants.BIND_BOUND.equals(bind.getBindStatus())) {
            if (expireIfPending(bind, now)) {
                loginService.closePending(bind.getId());
            } else {
                bind = refreshBind(bind, user);
                if (Objects.isNull(bind)) {
                    return buildExpiredStatus(scene);
                }
            }
        }
        return buildStatus(bind);
    }

    private ILinkBindSessionStatusResponse getPendingStatus(String scene, FrameUser user,
            AiIlinkUserBindEntity pendingBind) {
        if (!belongsToUser(pendingBind, user)) {
            return buildExpiredStatus(scene);
        }

        LocalDateTime now = LocalDateTime.now();
        if (Objects.nonNull(pendingBind.getBindExpireTime()) && !pendingBind.getBindExpireTime().isAfter(now)) {
            bindSessionCache.delete(pendingBind);
            loginService.closePending(pendingBind.getId());
            return buildExpiredStatus(scene);
        }
        return buildStatus(pendingBind);
    }

    /**
     * 查询当前用户在指定知识库下的最新有效绑定状态。
     * @param datasetId 知识库 ID
     * @param user 当前登录用户
     * @return 已绑定时返回绑定状态，否则返回未绑定状态
     */
    public ILinkBindSessionStatusResponse getCurrent(Long datasetId, FrameUser user) {
        if (Objects.isNull(datasetId) || Objects.isNull(user)) {
            return buildUnboundStatus(datasetId, user);
        }
        AiIlinkUserBindEntity bind = bindService.getOne(Wrappers.<AiIlinkUserBindEntity>lambdaQuery()
                .eq(AiIlinkUserBindEntity::getTenantId, getTenantId(user))
                .eq(AiIlinkUserBindEntity::getUserId, user.getId())
                .eq(AiIlinkUserBindEntity::getDefaultDatasetId, datasetId)
                .eq(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND)
                .eq(AiIlinkUserBindEntity::getEnabled, YesNoEnum.YES.getCode())
                .orderByDesc(AiIlinkUserBindEntity::getUpdateTime)
                .orderByDesc(AiIlinkUserBindEntity::getCreateTime)
                .last("LIMIT 1"), false);
        if (Objects.isNull(bind)) {
            return buildUnboundStatus(datasetId, user);
        }
        return buildStatus(bind);
    }

    private boolean expireIfPending(AiIlinkUserBindEntity bind, LocalDateTime now) {
        if (Objects.isNull(bind) || Objects.isNull(bind.getId()) || Objects.isNull(now)) {
            return false;
        }
        boolean updated = bindService.update(Wrappers.<AiIlinkUserBindEntity>lambdaUpdate()
                .set(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_EXPIRED)
                .set(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_EXPIRED)
                .eq(AiIlinkUserBindEntity::getId, bind.getId())
                .in(AiIlinkUserBindEntity::getBindStatus,
                        ILinkStatusConstants.BIND_WAIT_SCAN,
                        ILinkStatusConstants.BIND_WAIT_MESSAGE)
                .le(AiIlinkUserBindEntity::getBindExpireTime, now)
                .ne(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND));
        if (updated) {
            bind.setBindStatus(ILinkStatusConstants.BIND_EXPIRED);
            bind.setBotLoginStatus(ILinkStatusConstants.BOT_EXPIRED);
        }
        return updated;
    }

    private AiIlinkUserBindEntity refreshBind(AiIlinkUserBindEntity bind, FrameUser user) {
        if (Objects.isNull(bind)) {
            return null;
        }
        if (Objects.nonNull(bind.getId())) {
            AiIlinkUserBindEntity latest = bindService.getById(bind.getId());
            if (belongsToUser(latest, user)) {
                return latest;
            }
        }
        AiIlinkUserBindEntity latest = bindService.getByScene(bind.getBindScene());
        if (belongsToUser(latest, user)) {
            return latest;
        }
        return null;
    }

    private void expireAndClosePending(AiIlinkUserBindEntity bind, Throwable original) {
        try {
            Long bindId = Objects.isNull(bind) ? null : bind.getId();
            markBindExpired(bind);
            loginService.closePending(bindId);
        } catch (RuntimeException | Error exception) {
            original.addSuppressed(exception);
        }
    }

    private void markBindExpired(AiIlinkUserBindEntity bind) {
        if (Objects.isNull(bind) || Objects.isNull(bind.getId())) {
            return;
        }
        bindSessionCache.delete(bind);
        boolean updated = bindService.update(Wrappers.<AiIlinkUserBindEntity>lambdaUpdate()
                .set(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_EXPIRED)
                .set(AiIlinkUserBindEntity::getBotLoginStatus, ILinkStatusConstants.BOT_EXPIRED)
                .eq(AiIlinkUserBindEntity::getId, bind.getId())
                .ne(AiIlinkUserBindEntity::getBindStatus, ILinkStatusConstants.BIND_BOUND));
        if (updated) {
            bind.setBindStatus(ILinkStatusConstants.BIND_EXPIRED);
            bind.setBotLoginStatus(ILinkStatusConstants.BOT_EXPIRED);
        }
    }

    private void fillCreateResponse(ILinkBindSessionCreateResponse response, AiIlinkUserBindEntity bind,
            String qrCode, long ttlSeconds, LocalDateTime expireTime) {
        boolean ready = StrUtil.isNotBlank(qrCode);
        response.setReady(ready);
        response.setScene(bind.getBindScene());
        response.setCode(bind.getBindScene());
        response.setQrCodeContent(qrCode);
        response.setBindQrContent(qrCode);
        response.setBotLoginStatus(bind.getBotLoginStatus());
        response.setBindStatus(bind.getBindStatus());
        response.setUserId(bind.getUserId());
        response.setUsername(bind.getUsername());
        response.setDatasetId(bind.getDefaultDatasetId());
        response.setExpiresIn(ttlSeconds);
        response.setExpireTime(expireTime);
        response.setMessage(ready ? "请使用微信扫码绑定" : "iLink 二维码生成失败");
    }

    private ILinkBindSessionStatusResponse buildStatus(AiIlinkUserBindEntity bind) {
        ILinkBindSessionStatusResponse status = new ILinkBindSessionStatusResponse();
        status.setScene(bind.getBindScene());
        status.setCode(bind.getBindScene());
        status.setStatus(toFrontStatus(bind));
        status.setBound(ILinkStatusConstants.BIND_BOUND.equals(bind.getBindStatus()));
        status.setWaitingMessage(ILinkStatusConstants.BIND_WAIT_MESSAGE.equals(bind.getBindStatus()));
        status.setBindStatus(bind.getBindStatus());
        status.setBotLoginStatus(bind.getBotLoginStatus());
        status.setIlinkUserId(bind.getIlinkUserId());
        status.setBotId(bind.getBotId());
        status.setTenantId(bind.getTenantId());
        status.setUserId(bind.getUserId());
        status.setUsername(bind.getUsername());
        status.setDatasetId(bind.getDefaultDatasetId());
        status.setExpireTime(bind.getBindExpireTime());
        status.setMessage(buildStatusMessage(bind));
        return status;
    }

    private String toFrontStatus(AiIlinkUserBindEntity bind) {
        if (ILinkStatusConstants.BIND_BOUND.equals(bind.getBindStatus())) {
            return ILinkStatusConstants.FRONT_BOUND;
        }
        if (ILinkStatusConstants.BIND_EXPIRED.equals(bind.getBindStatus())
                || ILinkStatusConstants.BOT_EXPIRED.equals(bind.getBotLoginStatus())) {
            return ILinkStatusConstants.FRONT_EXPIRED;
        }
        return ILinkStatusConstants.FRONT_PENDING;
    }

    private String buildStatusMessage(AiIlinkUserBindEntity bind) {
        if (ILinkStatusConstants.BIND_BOUND.equals(bind.getBindStatus())) {
            return "绑定成功";
        }
        if (ILinkStatusConstants.BIND_EXPIRED.equals(bind.getBindStatus())
                || ILinkStatusConstants.BOT_EXPIRED.equals(bind.getBotLoginStatus())) {
            return "绑定二维码已过期";
        }
        if (ILinkStatusConstants.BIND_WAIT_MESSAGE.equals(bind.getBindStatus())) {
            return "请在微信中发送任意消息完成绑定";
        }
        return "请使用微信扫码绑定";
    }

    private ILinkBindSessionStatusResponse buildExpiredStatus(String scene) {
        ILinkBindSessionStatusResponse status = new ILinkBindSessionStatusResponse();
        status.setScene(scene);
        status.setCode(scene);
        status.setStatus(ILinkStatusConstants.FRONT_EXPIRED);
        status.setBound(false);
        status.setBindStatus(ILinkStatusConstants.BIND_EXPIRED);
        status.setBotLoginStatus(ILinkStatusConstants.BOT_EXPIRED);
        status.setMessage("绑定二维码已过期");
        return status;
    }

    private ILinkBindSessionStatusResponse buildUnboundStatus(Long datasetId, FrameUser user) {
        ILinkBindSessionStatusResponse status = new ILinkBindSessionStatusResponse();
        status.setStatus(ILinkStatusConstants.FRONT_PENDING);
        status.setBound(false);
        status.setDatasetId(datasetId);
        if (Objects.nonNull(user)) {
            status.setTenantId(getTenantId(user));
            status.setUserId(user.getId());
            status.setUsername(user.getUsername());
        }
        status.setMessage("未绑定");
        return status;
    }

    private boolean belongsToUser(AiIlinkUserBindEntity bind, FrameUser user) {
        return Objects.nonNull(bind) && Objects.nonNull(user) && Objects.equals(bind.getUserId(), user.getId())
                && Objects.equals(bind.getTenantId(), getTenantId(user));
    }

    private Long getTenantId(FrameUser user) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (Objects.nonNull(tenantId)) {
            return tenantId;
        }
        if (Objects.nonNull(user.getTenantId())) {
            return user.getTenantId();
        }
        return CommonConstants.TENANT_ID_1;
    }

    private String createScene() {
        return RandomUtil.randomStringUpper(16);
    }

	private void savePendingBind(AiIlinkUserBindEntity bind, long ttlSeconds) {
		if (Objects.isNull(bind.getId())) {
			bind.setId(IdWorker.getId());
		}
		for (int i = 0; i < SCENE_SAVE_ATTEMPTS; i++) {
			bind.setBindScene(createScene());
			if (isSceneAvailable(bind.getBindScene())) {
				bindSessionCache.save(bind, ttlSeconds);
				return;
			}
		}
		throw new IllegalStateException("创建 iLink 绑定会话场景值重复");
	}

	private boolean isSceneAvailable(String scene) {
		return Objects.isNull(bindSessionCache.getByScene(scene)) && Objects.isNull(bindService.getByScene(scene));
	}

	private long getBindSessionTtlSeconds() {
		Duration ttl = properties.getIlink().getBindSessionTtl();
        if (Objects.isNull(ttl)) {
            return MIN_TTL_SECONDS;
        }
        return Math.max(ttl.toSeconds(), MIN_TTL_SECONDS);
    }

}
