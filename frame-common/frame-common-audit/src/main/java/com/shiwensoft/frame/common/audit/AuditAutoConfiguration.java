package com.shiwensoft.frame.common.audit;

import com.shiwensoft.frame.admin.api.feign.RemoteAuditLogService;
import com.shiwensoft.frame.common.audit.aop.AuditAspect;
import com.shiwensoft.frame.common.audit.handle.DefaultAuditLogHandle;
import com.shiwensoft.frame.common.audit.handle.IAuditLogHandle;
import com.shiwensoft.frame.common.audit.handle.ICompareHandle;
import com.shiwensoft.frame.common.audit.handle.JavesCompareHandle;
import com.shiwensoft.frame.common.audit.support.AuditValueResolver;
import com.shiwensoft.frame.common.audit.support.SpelParser;
import com.shiwensoft.frame.common.core.util.KeyStrResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.Optional;

/**
 * 审计自动配置类
 *
 * @author frame
 * @date 2023/2/26
 */
@EnableAsync
@AutoConfiguration
@Import({ AuditAspect.class, SpelParser.class })
public class AuditAutoConfiguration {

	/**
	 * 默认注入 javers 的比较器实现
	 * @param auditNameHandleOptional 注入审计用户来源
	 * @return ICompareHandle
	 */
	@Bean
	@ConditionalOnMissingBean
    public ICompareHandle compareHandle(Optional<IAuditLogHandle> auditNameHandleOptional,
                                        AuditValueResolver auditValueResolver) {
        return new JavesCompareHandle(auditNameHandleOptional, auditValueResolver);
    }

    /**
     * 审计值解析器。
     *
     * @param applicationContext Spring 上下文
     * @return AuditValueResolver
     * @since 6.0
     */
    @Bean
    @ConditionalOnMissingBean
    public AuditValueResolver auditValueResolver(ApplicationContext applicationContext) {
        return new AuditValueResolver(applicationContext);
	}

	/**
	 * 默认的审计日志存储策略
	 * @return DefaultAuditLogHandle
	 */
	@Bean
	@ConditionalOnMissingBean
	public IAuditLogHandle auditLogHandle(RemoteAuditLogService logService, KeyStrResolver tenantKeyStrResolver) {
		return new DefaultAuditLogHandle(logService, tenantKeyStrResolver);
	}

}
