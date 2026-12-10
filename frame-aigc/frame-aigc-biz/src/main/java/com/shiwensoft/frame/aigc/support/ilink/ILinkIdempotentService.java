package com.shiwensoft.frame.aigc.support.ilink;

import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * iLink 入站消息幂等服务。
 *
 * @author frame
 * @date 2026/06/16
 */
@Service
@RequiredArgsConstructor
public class ILinkIdempotentService {

    private static final String DONE_KEY_PREFIX = "frame:aigc:ilink:msg:done:";

    private static final String PROCESSING_KEY_PREFIX = "frame:aigc:ilink:msg:processing:";

    private static final String KEY_VALUE = "1";

    private static final long MIN_PROCESSING_TTL_SECONDS = TimeUnit.MINUTES.toSeconds(3);

    private final RedisTemplate<String, Object> redisTemplate;

    private final AiKnowledgeProperties properties;

    /**
     * 判断消息是否已处理完成。
     * @param key 消息幂等键
     * @return 已完成返回 true
     */
    public boolean isDone(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(doneKey(key)));
    }

    /**
     * 尝试抢占消息处理权，基于 Redis SETNX 实现分布式互斥。
     * @param key 消息幂等键
     * @return 抢占成功返回 true，已被其它处理方占用返回 false
     */
    public boolean tryClaimProcessing(String key) {
        Boolean success = redisTemplate.opsForValue()
                .setIfAbsent(processingKey(key), KEY_VALUE, processingTtlSeconds(), TimeUnit.SECONDS);
        return Boolean.TRUE.equals(success);
    }

    /**
     * 标记消息处理完成并释放处理权。
     * @param key 消息幂等键
     */
    public void markDone(String key) {
        redisTemplate.opsForValue().set(doneKey(key), KEY_VALUE, ttlSeconds(), TimeUnit.SECONDS);
        releaseProcessing(key);
    }

    /**
     * 释放消息处理权，供处理失败回滚时调用以便后续重试。
     * @param key 消息幂等键
     */
    public void releaseProcessing(String key) {
        redisTemplate.delete(processingKey(key));
    }

    private String doneKey(String key) {
        return DONE_KEY_PREFIX + key;
    }

    private String processingKey(String key) {
        return PROCESSING_KEY_PREFIX + key;
    }

    private long ttlSeconds() {
        return Math.max(properties.getIlink().getIdempotentTtl().toSeconds(), 60L);
    }

    private long processingTtlSeconds() {
        return Math.max(ttlSeconds(), MIN_PROCESSING_TTL_SECONDS);
    }

}
