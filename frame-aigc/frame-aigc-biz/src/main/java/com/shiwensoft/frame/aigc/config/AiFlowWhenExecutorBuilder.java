package com.shiwensoft.frame.aigc.config;

import com.alibaba.ttl.threadpool.TtlExecutors;
import com.yomahub.liteflow.thread.ExecutorBuilder;
import com.yomahub.liteflow.thread.LiteFlowDefaultGlobalExecutorBuilder;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

import java.util.concurrent.ExecutorService;

/**
 * AI Flow LiteFlow WHEN 并行线程池构建器。
 * <p>
 * aiflow 的 switch 分支被编译为 LiteFlow {@code WHEN(...)} 并行表达式，分支节点会在 WHEN 线程池的新线程中执行。
 * 默认 WHEN 线程池是裸 {@link java.util.concurrent.ThreadPoolExecutor}，不透传 ThreadLocal，导致分支节点丢失
 * 认证上下文（SecurityContext）与租户上下文（TenantContextHolder）。
 * <p>
 * 本构建器在默认 WHEN 线程池外叠加两层上下文透传，不改变线程池本身行为：
 * <ul>
 *   <li>{@link TtlExecutors}：回放提交线程的 TransmittableThreadLocal（租户 tenantId / tenantSkip）。</li>
 *   <li>{@link DelegatingSecurityContextExecutorService}：任务执行前注入提交线程的 SecurityContext，
 *       执行后还原，线程复用安全。</li>
 * </ul>
 * 通过 {@code liteflow.global-thread-pool-executor-class} 启用。LiteFlow 以无参反射实例化本类，因此不能依赖 Spring 注入。
 *
 * @author frame
 * @date 2026/06/15
 */
public class AiFlowWhenExecutorBuilder implements ExecutorBuilder {

    @Override
    public ExecutorService buildExecutor() {
        // 复用 LiteFlow 默认全局线程池参数，仅叠加上下文透传
        return decorate(new LiteFlowDefaultGlobalExecutorBuilder().buildExecutor());
    }

    /**
     * 为线程池叠加认证与租户上下文透传。
     *
     * @param delegate 底层线程池
     * @return 透传上下文的线程池
     */
    static ExecutorService decorate(ExecutorService delegate) {
        // 透传租户上下文（TenantContextHolder 为 TransmittableThreadLocal）
        ExecutorService ttlExecutor = TtlExecutors.getTtlExecutorService(delegate);
        // 透传 Spring Security 认证上下文
        return new DelegatingSecurityContextExecutorService(ttlExecutor);
    }

}
