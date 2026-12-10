package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import freemarker.template.Configuration;
import freemarker.template.Template;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.anyline.entity.DataRow;
import org.anyline.entity.DataSet;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;

/**
 * 提示词构建器工具类
 * <p>
 * 提供提示词模板的渲染功能，支持从数据库加载模板并填充变量，文件作为降级方案，
 * 同时提供将数据转换为Markdown表格的功能
 * </p>
 *
 * @author frame
 * @date 2024/9/27
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class PromptBuilder {

	private final AiPromptTemplateService promptTemplateService;

	private final AipptPromptContract aipptPromptContract;

	/**
	 * FreeMarker 配置单例（线程安全，提升性能）
	 */
	private static final Configuration FREEMARKER_CONFIG = createFreeMarkerConfig();

	/**
	 * 创建 FreeMarker 配置
	 * @return FreeMarker Configuration 实例
	 */
	private static Configuration createFreeMarkerConfig() {
		Configuration cfg = new Configuration(Configuration.VERSION_2_3_32);
		cfg.setDefaultEncoding("UTF-8");
		cfg.setNumberFormat("0.######");
		cfg.setBooleanFormat("true,false");
		// 安全沙箱：禁用 ?new / ?api，阻断 SSTI → RCE
		FreeMarkerKit.harden(cfg);
		return cfg;
	}

	/**
	 * 渲染指定的提示词模板（兼容原有静态调用）
	 * <p>
	 * 优先从数据库加载模板，数据库不存在时回退到文件加载
	 * </p>
	 *
	 * @param code  提示词模板编码
	 * @param model 包含变量值的Map，用于替换模板中的占位符
	 * @return 渲染后的提示词字符串
	 */
	public static String render(String code, Map<String, Object> model) {
		return SpringContextHolder.getBean(PromptBuilder.class).doRender(code, model);
	}

	/**
	 * 使用默认参数渲染提示词模板
	 * <p>
	 * 自动添加系统时间作为默认变量，适用于不需要额外参数的简单模板
	 * </p>
	 *
	 * @param code 提示词模板编码
	 * @return 渲染后的提示词字符串，已包含当前系统时间
	 */
	public static String render(String code) {
		// 使用当前系统时间作为默认参数
		return render(code, Map.of(systemTime, DateUtil.now()));
	}

    /**
     * 直接渲染提示词内容。
     * <p>
     * 用于任务内保存的提示词副本，不再通过模板编码查询数据库。
     * </p>
     *
     * @param content      模板内容
     * @param templateType 模板类型
     * @param model        渲染参数
     * @return 渲染后的提示词字符串
     */
    public static String renderContent(String content, String templateType, Map<String, Object> model) {
        return SpringContextHolder.getBean(PromptBuilder.class).doRenderContent(content, templateType, model);
    }

	/**
	 * 核心渲染方法 - 从数据库加载提示词模板
	 * <p>
	 * 模板对象在 Service 层缓存（prompt:template），此处只做渲染。
	 * 渲染结果不缓存，因为参数经常变化，缓存命中率低。
	 * </p>
	 *
	 * @param code  提示词编码
	 * @param model 渲染参数
	 * @return 渲染后的提示词
	 */
	public String doRender(String code, Map<String, Object> model) {
		// 1. 尝试从数据库获取
		AiPromptTemplateEntity template = promptTemplateService.getByCode(code);

		// 2. 数据库不存在时回退到文件（过渡期兼容）
		if (template == null) {
			log.info("提示词模板[{}]数据库不存在，回退文件加载（迁移待完成）", code);
			return renderFromFile(code, model);
		}

		// 3. 记录数据库加载成功（便于监控迁移进度）
		log.debug("提示词模板[{}]从数据库加载成功 [version={}, type={}]",
				code, template.getVersion(), template.getTemplateType());

		// 4. 检查状态
		if (YesNoEnum.NO.getCode().equals(String.valueOf(template.getStatus()))) {
			throw new CheckedException("提示词模板已禁用: " + code);
		}

		// 5. AIPPT 在运行时也执行变量契约校验，避免旧数据库模板按新协议静默运行。
		if (aipptPromptContract.supports(code)) {
			return aipptPromptContract.render(code, template, model);
		}

		// 6. 根据模板类型渲染
		return renderTemplate(template.getContent(), template.getTemplateType(), model);
    }

    /**
     * 核心渲染方法 - 直接渲染提示词内容。
     *
     * @param content      模板内容
     * @param templateType 模板类型
     * @param model        渲染参数
     * @return 渲染后的提示词
     */
    public String doRenderContent(String content, String templateType, Map<String, Object> model) {
        if (StrUtil.isBlank(content)) {
            return StrUtil.EMPTY;
        }
        return renderTemplate(content, templateType, model);
	}

	/**
	 * 根据模板类型渲染提示词
	 *
	 * @param content      模板内容
	 * @param templateType 模板类型
	 * @param model        渲染参数
	 * @return 渲染后的提示词
	 */
	private String renderTemplate(String content, String templateType, Map<String, Object> model) {
		try {
			if (TemplateTypeEnum.FREEMARKER.getCode().equals(templateType)) {
				return renderFreeMarker(content, model);
			} else {
				return renderStringTemplate(content, model);
			}
		} catch (freemarker.template.TemplateException e) {
			log.error("FreeMarker 模板语法错误: {}", e.getMessage(), e);
			throw new CheckedException("模板语法错误: " + e.getMessage());
		} catch (java.io.IOException e) {
			log.error("模板 IO 读取失败: {}", e.getMessage(), e);
			throw new CheckedException("模板读取失败: " + e.getMessage());
		} catch (Exception e) {
			log.error("提示词渲染失败: {}", e.getMessage(), e);
			throw new CheckedException("提示词渲染失败: " + e.getMessage());
		}
	}

	/**
	 * FreeMarker 渲染
	 *
	 * @param content 模板内容
	 * @param model   渲染参数
	 * @return 渲染后的提示词
	 */
	private String renderFreeMarker(String content, Map<String, Object> model) throws Exception {
		// 渲染前关键字过滤（纵深防御）
		FreeMarkerKit.checkTemplateSecurity(content);
		Template template = new Template("inline", new StringReader(content), FREEMARKER_CONFIG);
		StringWriter writer = new StringWriter();
		template.process(model, writer);
		return writer.toString();
	}

	/**
	 * StringTemplate 渲染（使用 Spring AI PromptTemplate）
	 *
	 * @param content 模板内容
	 * @param model   渲染参数
	 * @return 渲染后的提示词
	 */
	private String renderStringTemplate(String content, Map<String, Object> model) {
		PromptTemplate promptTemplate = PromptTemplate.builder().template(content).build();
		return promptTemplate.render(model);
	}

	/**
	 * 从文件加载（降级方案，保留原有逻辑）
	 *
	 * @param code  提示词编码
	 * @param model 渲染参数
	 * @return 渲染后的提示词
	 */
	private String renderFromFile(String code, Map<String, Object> model) {
		ClassPathResource classPathResource = new ClassPathResource("prompts/" + code);
		PromptTemplate promptTemplate = PromptTemplate.builder().resource(classPathResource).build();
		return promptTemplate.render(model);
	}

	/**
	 * 将数据列表转换为Markdown表格格式
	 * <p>
	 * 根据第一行数据的键作为表头，将所有数据行格式化为Markdown表格。支持动态列数，自动处理空值
	 * </p>
	 *
	 * @param dataSet 包含表格数据的DataSet对象
	 * @return Markdown格式的表格字符串，如果列表为空则返回空字符串
	 */
    public static String toMarkdownTable(DataSet<DataRow> dataSet) {
		if (dataSet == null || dataSet.isEmpty() || dataSet.getRows().isEmpty())
			return "";

		// 获取表头（使用第一行数据的键集合）
        List<String> headers = dataSet.getRow(0).keys();

		// 构建Markdown表格
		StringBuilder sb = new StringBuilder();

		// 构建表头行
		sb.append("| ").append(String.join(" | ", headers)).append(" |\n");

		// 构建分隔行（每列都是---）
		sb.append("|").append(" --- |".repeat(headers.size())).append("\n");

		// 构建数据行
		for (DataRow row : dataSet.getRows()) {
			sb.append("| ");
			for (String header : headers) {
				// 使用getOrDefault处理可能的空值
				sb.append(row.getOrDefault(header, "")).append(" | ");
			}
			sb.append("\n");
		}

		return sb.toString();
	}

	/**
	 * 使用指定的字符串渲染提示词模板
	 *
	 * @param prompt 提示词
	 * @param model  包含变量值的Map，用于替换模板中的占位符
	 * @return 渲染后的提示词
	 */
	public static String renderString(String prompt, Map<String, Object> model) {
		PromptTemplate promptTemplate = PromptTemplate.builder().template(prompt).build();
		return promptTemplate.render(model);
	}

}
