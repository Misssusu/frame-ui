package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONUtil;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.DefaultObjectWrapper;
import freemarker.template.ObjectWrapper;
import freemarker.template.SimpleHash;
import freemarker.template.SimpleSequence;
import freemarker.template.TemplateModel;
import freemarker.template.TemplateModelException;
import freemarker.template.TemplateScalarModel;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Map;
import java.util.Collection;

/**
 * FreeMarker 安全工具类
 * <p>
 * 提示词模板内容来自数据库 / 接口请求体，属于不可信输入。FreeMarker 默认未做沙箱限制，
 * 攻击者可通过 {@code ?new} 实例化 {@code freemarker.template.utility.Execute} 等危险类，
 * 或经反射链（{@code .class.protectionDomain.classLoader.loadClass}）执行任意命令（SSTI → RCE）。
 * <p>
 * 本工具提供两层防御：
 * <ol>
 * <li>{@link #harden(Configuration)}：引擎沙箱，禁用 {@code ?new} 实例化任意类、关闭 {@code ?api} 反射入口。</li>
 * <li>{@link #checkTemplateSecurity(String)}：渲染前关键字过滤，命中反射 / 命令执行原语即拒绝（早失败）。</li>
 * </ol>
 *
 * @author frame
 * @date 2026/6/4
 */
public final class FreeMarkerKit {

	private FreeMarkerKit() {
	}

	/**
	 * 安全渲染用的 FreeMarker 配置，全局初始化一次（已施加 {@link #harden(Configuration)} 沙箱）。
	 */
	private static final Configuration RENDER_CONFIG = buildRenderConfig();

	/**
	 * 变量文本化 JSON 配置：保留 null，日期按 yyyy-MM-dd HH:mm:ss 输出。
	 */
	private static final JSONConfig TEXT_JSON_CONFIG = JSONConfig.create()
		.setIgnoreNullValue(false)
		.setDateFormat(DatePattern.NORM_DATETIME_PATTERN);

	private static Configuration buildRenderConfig() {
		Configuration cfg = new Configuration(Configuration.VERSION_2_3_32);
		cfg.setDefaultEncoding("UTF-8");
		cfg.setLocalizedLookup(false);
		// 节点输出的数字 / 布尔值原样插值：不加千分位、不截断小数，布尔输出 true/false 而非报错
		cfg.setNumberFormat("c");
		cfg.setBooleanFormat("c");
		cfg.setObjectWrapper(new TextContainerWrapper());
		harden(cfg);
		return cfg;
	}

	/**
	 * 安全渲染 FreeMarker 模板字符串。
	 * <p>
	 * 使用已加固的配置（禁用 {@code ?new} / {@code ?api}），从根上阻断 SSTI → RCE。 不套用关键字黑名单：调用方多为自然语言场景（如
	 * AI Flow 提示词），黑名单会误拦正常技术文本。
	 * @param template 模板字符串
	 * @param model 变量数据
	 * @return 渲染结果
	 */
	public static String render(String template, Map<String, Object> model) {
		if (StrUtil.isBlank(template)) {
			return StrUtil.EMPTY;
		}
		try (StringWriter writer = new StringWriter()) {
			new Template("ai-render", new StringReader(template), RENDER_CONFIG).process(model, writer);
			return writer.toString();
		}
		catch (Exception e) {
			throw new IllegalStateException("模板渲染失败: " + e.getMessage(), e);
		}
	}

	/**
	 * 将对象 / 数组变量转为 JSON 文本。
	 * @param value 变量值
	 * @param pretty 是否缩进输出
	 * @return JSON 文本
	 */
	public static String toJson(Object value, boolean pretty) {
		return JSONUtil.parse(value, TEXT_JSON_CONFIG).toJSONString(pretty ? 2 : 0);
	}

	/** 容器直接插值时输出紧凑 JSON，同时保留属性访问、下标、遍历和 join 等结构化操作。 */
	private static final class TextContainerWrapper extends DefaultObjectWrapper {
		private TextContainerWrapper() {
			super(Configuration.VERSION_2_3_32);
		}

		@Override
		public TemplateModel wrap(Object value) throws TemplateModelException {
			if (value instanceof Map<?, ?> map) {
				return new TextHash(map, this);
			}
			if (value instanceof Collection<?> collection) {
				return new TextSequence(collection, this);
			}
			if (ArrayUtil.isArray(value)) {
				return new TextSequence(Convert.toList(value), this);
			}
			return super.wrap(value);
		}
	}

	private static final class TextHash extends SimpleHash implements TemplateScalarModel {
		private final Map<?, ?> value;

		private TextHash(Map<?, ?> value, ObjectWrapper wrapper) {
			super(value, wrapper);
			this.value = value;
		}

		@Override
		public String getAsString() {
			return toJson(value, false);
		}
	}

	private static final class TextSequence extends SimpleSequence implements TemplateScalarModel {
		private final Collection<?> value;

		private TextSequence(Collection<?> value, ObjectWrapper wrapper) {
			super(value, wrapper);
			this.value = value;
		}

		@Override
		public String getAsString() {
			return toJson(value, false);
		}
	}

	/**
	 * 模板高危关键字黑名单。
	 * <p>
	 * 聚焦 FreeMarker SSTI 利用链关键 token，正常提示词模板不会出现，命中即拒绝渲染（早失败）。 真正的安全边界是
	 * {@link #harden(Configuration)} 的引擎沙箱，本黑名单仅作纵深防御。
	 */
	private static final String[] DANGER_TOKENS = { "?new", "?api", "freemarker.", "getClassLoader", "loadClass",
			"protectionDomain", "getRuntime", "java.lang.Runtime", "ProcessBuilder", "scriptEngine" };

	/**
	 * 对 FreeMarker 配置施加安全沙箱。
	 * @param cfg FreeMarker 配置
	 */
	public static void harden(Configuration cfg) {
		// 禁止 ?new 实例化任意类（FreeMarker SSTI 主向量）
		cfg.setNewBuiltinClassResolver(TemplateClassResolver.ALLOWS_NOTHING_RESOLVER);
		// 关闭 ?api 内置，阻断经 Java API 的反射访问
		cfg.setAPIBuiltinEnabled(false);
	}

	/**
	 * 渲染 / 保存前的安全校验：拦截包含反射 / 命令执行关键字的模板。
	 * @param template 模板内容
	 */
	public static void checkTemplateSecurity(String template) {
		if (StrUtil.isBlank(template)) {
			return;
		}
		Assert.isFalse(StrUtil.containsAnyIgnoreCase(template, DANGER_TOKENS), "模板包含非法内容，已被安全策略拦截");
	}

}
