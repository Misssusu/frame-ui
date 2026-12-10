package com.shiwensoft.frame.admin.config;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.service.SysOauthClientDetailsService;
import com.shiwensoft.frame.admin.service.SysTenantService;
import com.shiwensoft.frame.common.core.constant.CacheConstants;
import com.shiwensoft.frame.common.data.cache.RedisUtils;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.annotation.RedisListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @author frame
 * @date 2020/11/18
 * <p>
 * oauth 客户端认证参数初始化
 */
@Slf4j
@Service
@RequiredArgsConstructor
@SuppressWarnings("all")
public class ClientDetailsInitRunner {

	private final SysOauthClientDetailsService clientDetailsService;

	private final SysTenantService tenantService;

	/**
     * ApplicationReadyEvent 使用 TransactionalEventListener 时启动时无法获取到事件
	 */
	@Async
	@Order
    @EventListener({ApplicationReadyEvent.class})
	public void webServerInit() {
		this.initClientDetails();
	}

	@Async
	@Order
	@TransactionalEventListener({ ClientDetailsInitEvent.class })
	public void initClientDetails() {
		log.debug("初始化客户端信息开始 ");

		// 1. 查询全部租户循环遍历
		tenantService.list().forEach(tenant -> {
			TenantBroker.runAs(tenant.getId(), tenantId -> {
				// 2. 查询当前租户的所有客户端信息 (排除客户端扩展信息为空)
				clientDetailsService.list().stream().filter(client -> {
					return StrUtil.isNotBlank(client.getAdditionalInformation());
				}).forEach(client -> {
					// 3. 拼接key 1:client_config_flag:clinetId
					String key = String.format("%s:%s:%s", tenantId, CacheConstants.CLIENT_FLAG, client.getClientId());
					// 4. hashkey clientId 保存客户端信息
					RedisUtils.set(key, client.getAdditionalInformation());
				});
			});
		});

		log.debug("初始化客户端信息结束 ");
	}

	/**
	 * 客户端刷新事件
	 */
	public static class ClientDetailsInitEvent extends ApplicationEvent {

		public ClientDetailsInitEvent(Object source) {
			super(source);
		}

	}

	/**
	 * redis 监听配置,监听 upms_redis_client_reload_topic,重新加载客户端配置
	 */
	@RedisListener(topic = CacheConstants.CLIENT_REDIS_RELOAD_TOPIC)
	public void onClientReload(String message) {
		log.warn("接收到 Redis 重新加载客户端配置事件");
		initClientDetails();
	}

}
