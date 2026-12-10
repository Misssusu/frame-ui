package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

import java.time.Duration;

/**
 * 微信 iLink Bot 配置。
 *
 * @author frame
 * @date 2026/06/16
 */
@Data
public class ILinkProperties {

    /**
     * 是否启用 iLink Bot。
     */
    private boolean enabled = false;

    /**
     * 轮询间隔。
     */
    private Duration pollInterval = Duration.ofSeconds(1);

    /**
     * 发送文本前展示输入态的延迟。
     */
    private long sendTypingDelay = 1500L;

    /**
     * 连接 iLink 服务的超时时间，单位毫秒。
     */
    private long connectTimeoutMs = 15000L;

    /**
     * 读取 iLink 响应的超时时间，单位毫秒；需大于轮询长连接耗时。
     */
    private long readTimeoutMs = 35000L;

    /**
     * 写入 iLink 请求的超时时间，单位毫秒。
     */
    private long writeTimeoutMs = 15000L;

    /**
     * 是否开启 iLink 长连接心跳。
     */
    private boolean heartbeatEnabled = true;

    /**
     * 心跳发送间隔，单位毫秒。
     */
    private long heartbeatIntervalMs = 30000L;

    /**
     * iLink 通道协议版本。
     */
    private String channelVersion = "1.0.0";

    /**
     * 入站消息幂等缓存时间。
     */
    private Duration idempotentTtl = Duration.ofMinutes(10);

    /**
     * 前端扫码绑定会话有效期。
     */
    private Duration bindSessionTtl = Duration.ofMinutes(5);

}
