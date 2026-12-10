package com.shiwensoft.frame.common.job;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.sql.SqlInjectionUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.SchedulerName;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.serializer.JavaSerializer;
import com.github.kagkarlsson.scheduler.serializer.SerializerWithFallbackDeserializers;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.shiwensoft.frame.common.job.annotation.EnableFrameDbJob;
import com.shiwensoft.frame.common.job.handler.JobHandlerRegistry;
import com.shiwensoft.frame.common.job.mapper.JobLogMapper;
import com.shiwensoft.frame.common.job.model.JobDefinition;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import com.shiwensoft.frame.common.job.service.JobExecutor;
import com.shiwensoft.frame.common.job.service.JobLogStore;
import com.shiwensoft.frame.common.job.service.JobManagementService;
import com.shiwensoft.frame.common.job.service.JobService;
import com.shiwensoft.frame.common.job.web.JobController;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.event.InstancePreRegisteredEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

import javax.sql.DataSource;
import java.util.UUID;

@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
		beforeName = "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration")
@ConditionalOnBean(value = DataSource.class, annotation = EnableFrameDbJob.class)
@EnableConfigurationProperties(JobProperties.class)
@Import({ JobController.class, JobManagementService.class })
@AutoConfigurationPackage(basePackageClasses = JobLogMapper.class)
public class DbJobAutoConfiguration {

	@Bean
	public JobHandlerRegistry jobHandlerRegistry() {
		return new JobHandlerRegistry();
	}

	@Bean
	public JobLogStore jobLogStore(JobLogMapper logs, Environment environment) {
		return new JobLogStore(logs, environment.getRequiredProperty("spring.application.name"));
	}

	/**
	 * @param store 执行日志存储
	 * @param handlers 已注册的任务处理器
	 * @param mapper 应用的 ObjectMapper，缺失时使用默认配置
	 * @return 执行回调与收尾逻辑
	 */
	@Bean
	public JobExecutor jobExecutor(JobLogStore store, JobHandlerRegistry handlers,
			ObjectProvider<ObjectMapper> mapper) {
		return new JobExecutor(store, handlers, mapper.getIfAvailable(() -> Jackson2ObjectMapperBuilder.json().build()));
	}

	/**
	 * @param executor 执行回调与收尾逻辑
	 * @return 本服务唯一的 db-scheduler 任务类型
	 */
	@Bean
	public Task<JobDefinition> frameJobTask(JobExecutor executor) {
		return Tasks.custom(JobExecutor.TASK_NAME, JobDefinition.class)
			.onFailure(executor::failed)
			.onDeadExecution(executor::abandoned)
			.execute(executor::execute);
	}

	/**
	 * 创建本服务的调度器，启动在所有处理器注册之后进行。
	 * @param dataSource 业务数据源，调度表与业务表在同一库中
	 * @param task 本服务唯一的任务类型
	 * @param properties 线程数、轮询间隔和调度表名
	 * @param store 提供服务名，用于生成调度器名称
	 * @return 尚未启动的调度器
	 * @throws IllegalArgumentException 线程数或轮询间隔不大于零，或调度表名含注入特征
	 */
	@Bean(destroyMethod = "stop")
	public Scheduler frameJobScheduler(DataSource dataSource, @Qualifier("frameJobTask") Task<JobDefinition> task,
			JobProperties properties, JobLogStore store) {
		if (properties.getThreads() < 1 || properties.getPollingInterval().isNegative()
				|| properties.getPollingInterval().isZero()) {
			throw new IllegalArgumentException("任务线程数和轮询间隔必须大于零");
		}
		// 表名会拼入调度器和行锁 SQL。
		if (SqlInjectionUtils.check(properties.getTableName())) {
			throw new IllegalArgumentException("无效的调度表名：" + properties.getTableName());
		}
		// picked_by 为 VARCHAR(50)：服务名前 13 位 + "-" + 36 位 UUID，既能区分服务又不超长。
		String node = StrUtil.subPre(store.serviceName(), 13) + StrUtil.DASHED + UUID.randomUUID();
		// 代理让调度器的读写加入调用方的 Spring 事务，例如业务模块在同一事务里保存任务和业务数据。
		return Scheduler.create(new TransactionAwareDataSourceProxy(dataSource), task)
			.schedulerName(new SchedulerName.Fixed(node))
			.tableName(properties.getTableName())
			// shortcut: 滚动升级期间旧节点只能读 Java 序列化，所以仍以 Java 写入；JSON 只作读取回退。
			// 所有节点都升级到能读 JSON 的版本后，再把两者对调改为写 JSON。
			.serializer(new SerializerWithFallbackDeserializers(new JavaSerializer(), new JacksonSerializer()))
			.threads(properties.getThreads())
			.pollingInterval(properties.getPollingInterval())
			.shutdownMaxWait(properties.getShutdownMaxWait())
			// 与 DDL 约定一致，execution_time 等时间列统一按 UTC 存储。
			.alwaysPersistTimestampInUTC()
			.build();
	}

	@Bean
	public SmartInitializingSingleton jobSchedulerStarter(JobHandlerRegistry handlers,
			ConfigurableListableBeanFactory factory, @Qualifier("frameJobScheduler") Scheduler scheduler) {
		return () -> {
			handlers.initialize(factory);
			scheduler.start();
		};
	}

	/**
	 * @param store 执行日志存储
	 * @param handlers 已注册的任务处理器
	 * @param scheduler 本服务的调度器
	 * @param task 本服务唯一的任务类型
	 * @param dataSource 与调度器相同的数据源，用于行锁
	 * @param properties 提供已校验的调度表名
	 * @return 任务管理服务
	 */
	@Bean
	public JobService jobService(JobLogStore store, JobHandlerRegistry handlers,
			@Qualifier("frameJobScheduler") Scheduler scheduler, @Qualifier("frameJobTask") Task<JobDefinition> task,
			DataSource dataSource, JobProperties properties) {
		return new JobService(store, handlers, scheduler, task, dataSource, properties.getTableName());
	}

	/**
	 * 在注册实例前声明 DB Job 能力和执行器请求路径。
	 * @param environment 当前应用的 Web 上下文配置
	 * @return 用于补充实例元数据的注册监听器
	 */
	@Bean
	public ApplicationListener<InstancePreRegisteredEvent> jobServiceMetadata(Environment environment) {
		return event -> {
			event.getRegistration().getMetadata().put(JobProperties.MODE_METADATA, JobProperties.DB_SCHEDULER);
			event.getRegistration()
				.getMetadata()
				.put(JobProperties.PATH_METADATA,
						environment.getProperty("server.servlet.context-path", StrUtil.EMPTY));
		};
	}

}
