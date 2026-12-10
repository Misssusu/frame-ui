package com.shiwensoft.frame.common.job.handler;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.job.annotation.FrameJobHandler;
import org.springframework.aop.framework.autoproxy.AutoProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 在所有单例与代理就绪后注册注解方法，再启动调度器。 */
public final class JobHandlerRegistry {

	private final Map<String, RegisteredHandler> handlers = new TreeMap<>();

	public void initialize(ConfigurableListableBeanFactory factory) {
		for (String beanName : factory.getBeanNamesForType(Object.class, false, false)) {
			Class<?> type = AutoProxyUtils.determineTargetClass(factory, beanName);
			if (type == null)
				continue;
			Map<Method, FrameJobHandler> methods = MethodIntrospector.selectMethods(type,
					(MethodIntrospector.MetadataLookup<FrameJobHandler>) method -> AnnotatedElementUtils
						.findMergedAnnotation(method, FrameJobHandler.class));
			for (var entry : methods.entrySet()) {
				Method method = entry.getKey();
				FrameJobHandler annotation = entry.getValue();
				String name = annotation.value();
				if (!name.matches("[a-zA-Z0-9_.-]{1,100}")) {
					throw new IllegalArgumentException("任务处理器名称必须为 1～100 位字母、数字、下划线、点或短横线");
				}
				if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
						|| !R.class.isAssignableFrom(method.getReturnType())
						|| !(method.getParameterCount() == 0 || (method.getParameterCount() == 1
								&& method.getParameterTypes()[0] == JobContext.class))) {
					throw new IllegalArgumentException("任务方法必须为 public 非静态方法，返回 R，参数为空或单个 JobContext：" + method);
				}
				Object bean = factory.getBean(beanName);
				Method invocable = AopUtils.selectInvocableMethod(method, bean.getClass());
				String description = StringUtils.hasText(annotation.description()) ? annotation.description() : name;
				if (handlers.putIfAbsent(name, new RegisteredHandler(bean, invocable, description, annotation.applicationManaged())) != null) {
					throw new IllegalArgumentException("重复的任务处理器：" + name);
				}
			}
		}
	}

	public RegisteredHandler require(String name) {
		RegisteredHandler handler = handlers.get(name);
		if (handler == null)
			throw new IllegalArgumentException("任务处理器未注册：" + name);
		return handler;
	}

	public boolean applicationManaged(String name) {
		var handler = handlers.get(name);
		return handler != null && handler.applicationManaged();
	}

	/**
	 * 列出业务托管处理器名称，用于从通用日志查询中排除其历史日志。
	 * @return 处理器名称列表，没有时为空列表
	 */
	public List<String> managedHandlers() {
		return handlers.keySet().stream().filter(this::applicationManaged).toList();
	}

	public List<Descriptor> descriptors() {
		return handlers.entrySet()
			.stream()
			.filter(entry -> !entry.getValue().applicationManaged())
			.map(entry -> new Descriptor(entry.getKey(), entry.getValue().description()))
			.toList();
	}

	public record RegisteredHandler(Object bean, Method method, String description, boolean applicationManaged) {

		public R<?> execute(JobContext context) throws Exception {
			try {
				return (R<?>) method.invoke(bean,
						method.getParameterCount() == 0 ? new Object[0] : new Object[] { context });
			}
			catch (InvocationTargetException ex) {
				if (ex.getCause() instanceof Exception cause)
					throw cause;
				if (ex.getCause() instanceof Error cause)
					throw cause;
				throw new IllegalStateException(ex.getCause());
			}
		}
	}

	public record Descriptor(String name, String description) {
	}

}
