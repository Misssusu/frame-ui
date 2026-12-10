package com.shiwensoft.frame.aigc.support.util;

import com.shiwensoft.frame.aigc.dto.SkillMetadataDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SKILL.md 文件解析器
 * <p>
 * 解析 Claude Code Skills 格式的 SKILL.md 文件，支持两种格式：
 * <ul>
 *   <li>带 YAML frontmatter：以 --- 包裹的 YAML 头部 + Markdown 正文</li>
 *   <li>纯 Markdown：整个文件作为技能指令内容</li>
 * </ul>
 * 解析后的元信息包括：name、description、allowed-tools、model、context、agent 等配置项。
 *
 * @author frame
 * @date 2026-02-09
 */
@Slf4j
@Component
public class SkillMdParser {

	private static final Pattern FRONTMATTER_PATTERN = Pattern.compile("^---\\s*\\n(.*?)\\n---\\s*\\n(.*)$",
			Pattern.DOTALL);

	/**
	 * 解析 SKILL.md 文件内容
	 * <p>
	 * 支持两种格式：带 YAML frontmatter 的文件（以 --- 分隔）和纯 Markdown 文件
	 * @param content SKILL.md 文件的完整文本内容
	 * @return 解析后的元信息 DTO，包含 YAML 配置项和 Markdown 正文
	 */
	public SkillMetadataDTO parse(String content) {
		SkillMetadataDTO dto = new SkillMetadataDTO();
        dto.setOriginContent(content);
		Matcher matcher = FRONTMATTER_PATTERN.matcher(content.trim());
		if (matcher.matches()) {
			String yamlPart = matcher.group(1);
			String markdownPart = matcher.group(2);

			// 解析 YAML frontmatter
			parseYamlFrontmatter(yamlPart, dto);

			// 设置 Markdown 内容
			dto.setMarkdownContent(markdownPart.trim());
		}
		else {
			// 没有 frontmatter，整个内容作为 Markdown
			dto.setMarkdownContent(content.trim());
		}

		return dto;
	}

	/**
	 * 解析 YAML frontmatter 并填充到 DTO
	 * <p>
	 * 提取的字段包括：name、description、disable-model-invocation、user-invocable、
	 * allowed-tools、model、context、agent、argument-hint
	 * @param yaml YAML 字符串（不含 --- 分隔符）
	 * @param dto 目标 DTO 对象
	 */
	private void parseYamlFrontmatter(String yaml, SkillMetadataDTO dto) {
		try {
			Yaml yamlParser = new Yaml();
			Map<String, Object> frontmatter = yamlParser.load(yaml);

			if (frontmatter == null) {
				return;
			}

			dto.setName((String) frontmatter.get("name"));
			dto.setDescription((String) frontmatter.get("description"));
			dto.setDisableModelInvocation(Boolean.TRUE.equals(frontmatter.get("disable-model-invocation")));
			dto.setUserInvocable(
					frontmatter.get("user-invocable") == null || Boolean.TRUE.equals(frontmatter.get("user-invocable")));
			dto.setAllowedTools((String) frontmatter.get("allowed-tools"));
			dto.setModel((String) frontmatter.get("model"));
			dto.setContext((String) frontmatter.get("context"));
			dto.setAgent((String) frontmatter.get("agent"));
			dto.setArgumentHint((String) frontmatter.get("argument-hint"));

		}
		catch (Exception e) {
			log.warn("Failed to parse YAML frontmatter: {}", e.getMessage());
		}
	}

}
