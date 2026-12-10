package com.shiwensoft.frame.common.datasource.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * @author frame
 * @date 2022/8/8
 *
 * 注入SQL 格式化的插件
 */
@ConditionalOnClass(name = "com.shiwensoft.frame.common.data.mybatis.DruidSqlLogFilter")
public class DynamicLogConfiguration {

}
