package com.shiwensoft.frame.common.job.annotation;

import com.shiwensoft.frame.common.job.DbJobAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 开启 db-scheduler 任务调度和集中管理接口。 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@ImportAutoConfiguration(DbJobAutoConfiguration.class)
public @interface EnableFrameDbJob {

}
