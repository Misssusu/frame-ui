package com.shiwensoft.frame.admin.service.impl;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.discovery.NacosServiceDiscovery;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.shiwensoft.frame.admin.service.JobServiceDirectory;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import com.shiwensoft.frame.common.job.service.JobManagementService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/** 从本地应用和 Nacos 注册中心查找任务执行器。 */
@Service
public class JobServiceDirectoryImpl implements JobServiceDirectory {

	private static final int PAGE_SIZE = 100;

	private final String localService;

	private final boolean discoveryEnabled;

	private final NacosDiscoveryProperties discovery;

	public JobServiceDirectoryImpl(ObjectProvider<JobManagementService> jobs,
			ObjectProvider<NacosDiscoveryProperties> discovery, Environment environment) {
		this.localService = Objects.isNull(jobs.getIfAvailable()) ? null
				: environment.getRequiredProperty("spring.application.name");
		this.discoveryEnabled = environment.getProperty("spring.cloud.discovery.enabled", Boolean.class, true);
		this.discovery = discoveryEnabled ? discovery.getIfAvailable() : null;
	}

	@Override
	public List<String> services() {
		TreeSet<String> services = new TreeSet<>();
		if (Objects.nonNull(localService)) {
			services.add(localService);
		}
		if (discoveryEnabled) {
			try {
				NamingService registry = registry();
				int page = 0;
				ListView<String> names;
				do {
					page++;
					names = registry.getServicesOfServer(page, PAGE_SIZE, discovery.getGroup());
					for (String name : names.getData()) {
						// 注册中心列出的服务可复用 Nacos 实例订阅缓存。
						if (!local(name) && executor(registry, name, true).isPresent()) {
							services.add(name);
						}
					}
				}
				while ((long) page * PAGE_SIZE < names.getCount() && !names.getData().isEmpty());
			}
			catch (NacosException ex) {
				throw unavailable(ex);
			}
		}
		return List.copyOf(services);
	}

	@Override
	public boolean local(String service) {
		return Objects.nonNull(localService) && localService.equals(service);
	}

	@Override
	public ServiceInstance resolve(String service) {
		if (!discoveryEnabled) {
			throw new IllegalStateException("目标服务未注册或已离线");
		}
		try {
			// 请求路径中的服务名只做一次查询，避免为任意输入创建订阅。
			return executor(registry(), service, false)
				.map(instance -> NacosServiceDiscovery.hostToServiceInstance(instance, service))
				.orElseThrow(() -> new IllegalStateException("目标服务未启用 db-scheduler 或已离线"));
		}
		catch (NacosException ex) {
			throw unavailable(ex);
		}
	}

	private Optional<Instance> executor(NamingService registry, String service, boolean subscribe)
			throws NacosException {
		return registry.selectInstances(service, discovery.getGroup(), true, subscribe)
			.stream()
			.filter(instance -> JobProperties.DB_SCHEDULER
				.equals(instance.getMetadata().get(JobProperties.MODE_METADATA)))
			.findFirst();
	}

	private NamingService registry() {
		if (Objects.isNull(discovery)) {
			throw unavailable(null);
		}
		try {
			return discovery.namingServiceInstance();
		}
		catch (RuntimeException ex) {
			// NacosServiceManager 将初始化失败的 NacosException 包装为 RuntimeException。
			throw unavailable(ex);
		}
	}

	private static ResponseStatusException unavailable(Exception cause) {
		return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "任务服务注册中心不可用，请稍后重试", cause);
	}

}
