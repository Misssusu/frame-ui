package com.shiwensoft.frame.codegen.config;

import lombok.Data;
import org.anyline.util.ConfigTable;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 代码生成默认配置类
 *
 * @author frame
 * @date 2024/7/15
 */
@Data
@Configuration(proxyBeanMethods = false)
@ConfigurationProperties(prefix = FrameCodeGenDefaultProperties.PREFIX)
public class FrameCodeGenDefaultProperties implements InitializingBean {

	public static final String PREFIX = "frame.codegen";

	/**
	 * 是否开启在线更新
	 */
	private boolean autoCheckVersion = false;

	/**
	 * 分支名称，默认为 master
	 */
	private String branch = "master";

	/**
	 * 模板原始文件根地址，后面追加分支和文件路径
	 */
	private String onlineUrl = "https://raw.githubusercontent.com/pig-mesh/CGTM";

	/**
	 * 生成代码的包名
	 */
	private String packageName = "com.shiwensoft.frame";

	/**
	 * 生成代码的版本
	 */
	private String version = "1.0.0";

	/**
	 * 生成代码的模块名
	 */
	private String moduleName = "admin";

	/**
	 * 生成代码的后端路径
	 */
	private String backendPath = "frame";

	/**
	 * 生成代码的前端路径
	 */
	private String frontendPath = "frame-ui";

	/**
	 * 生成代码的作者
	 */
	private String author = "frame";

	/**
	 * 生成代码的邮箱
	 */
	private String email = "sw@frame.vip";

	/**
	 * 表单布局（一列、两列）
	 */
	private Integer formLayout = 2;

	/**
	 * 下载方式 （0 文件下载、1写入目录）
	 */
	private String generatorType = "0";

	/**
	 * 是否同步路由
	 */
	private String syncRoute = "0";

	/**
	 * <a href="http://doc.anyline.org/aa/3c_14011">集成mybatis动态数据源</a>
	 * @throws Exception 例外
	 */
	@Override
	public void afterPropertiesSet() throws Exception {
		ConfigTable.KEEP_ADAPTER = 0;
	}

}
