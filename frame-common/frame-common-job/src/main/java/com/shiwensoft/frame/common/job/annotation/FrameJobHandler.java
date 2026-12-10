package com.shiwensoft.frame.common.job.annotation;

import java.lang.annotation.*;

/** 声明可在任务管理页面选择的同步业务方法，返回 R，参数为空或单个 JobContext。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface FrameJobHandler {

	String value();

	String description() default "";

	/** 业务模块自行管理任务配置和重启恢复，通用管理 API 不提供此处理器的写入口。 */
	boolean applicationManaged() default false;

}
