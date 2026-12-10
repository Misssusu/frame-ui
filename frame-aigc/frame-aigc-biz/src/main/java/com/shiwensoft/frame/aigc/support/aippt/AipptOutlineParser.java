package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AI 演示文稿 Markdown 大纲解析器。
 */
@Component
public class AipptOutlineParser {

	private static final Pattern LINE_BREAK = Pattern.compile("\\R");

	public AipptOutlineVO parseEditableText(String markdown, String title, String coverSubtitle, String endText) {
		return parse(markdown, title, coverSubtitle, endText);
	}

	public AipptOutlineVO parse(String markdown, String title, String coverSubtitle, String endText) {
		if (StrUtil.isBlank(markdown)) {
			throw invalid("大纲内容为空");
		}
		if (markdown.getBytes(StandardCharsets.UTF_8).length > AipptConstants.OUTLINE_OUTPUT_MAX_BYTES) {
			throw invalid("大纲内容大小超限");
		}

		AipptOutlineVO outline = new AipptOutlineVO();
		outline.setTitle(requiredText(title, "演示文稿标题", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH));
		outline.setCoverSubtitle(optionalText(coverSubtitle, AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH));
		outline.setEndText(requiredText(endText, "结束语", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH));
		List<AipptOutlineSectionVO> sections = new ArrayList<>();
		outline.setSections(sections);
		AipptOutlineSectionVO currentSection = null;
		AipptOutlinePageVO currentPage = null;
		int pageIndex = 0;

		for (String rawLine : markdown.split("\\R", -1)) {
			String line = rawLine.strip();
			if (line.isEmpty()) {
				continue;
			}
			if (line.startsWith("## ")) {
				currentSection = new AipptOutlineSectionVO();
				currentSection.setId("section-" + (sections.size() + 1));
				currentSection.setTitle(fittedRequiredText(line.substring(3), "章节标题",
						AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH));
				currentSection.setPages(new ArrayList<>());
				sections.add(currentSection);
				currentPage = null;
				continue;
			}
			if (line.startsWith("> ")) {
				if (currentSection == null || currentPage != null) {
					throw invalid("章节简介必须紧跟章节标题");
				}
				currentSection.setDescription(fittedRequiredText(line.substring(2), "章节简介",
						AipptConstants.OUTLINE_LONG_TEXT_MAX_LENGTH));
				continue;
			}
			if (line.startsWith("### ")) {
				if (currentSection == null) {
					throw invalid("页面前缺少所属章节");
				}
				currentPage = new AipptOutlinePageVO();
				currentPage.setId("page-" + (++pageIndex));
				currentPage.setTitle(fittedRequiredText(line.substring(4), "页面标题",
						AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH));
				currentPage.setPoints(new ArrayList<>());
				currentSection.getPages().add(currentPage);
				continue;
			}
			if (line.startsWith("- ")) {
				if (currentPage == null) {
					throw invalid("页面要点前缺少页面标题");
				}
				currentPage.getPoints().add(fittedRequiredText(line.substring(2), "页面要点",
						AipptConstants.OUTLINE_LONG_TEXT_MAX_LENGTH));
				continue;
			}
			throw invalid("存在不支持的大纲层级或文本");
		}

		if (sections.isEmpty()) {
			throw invalid("章节不能为空");
		}
		for (AipptOutlineSectionVO section : sections) {
			if (section.getPages().isEmpty()) {
				throw invalid("每个章节至少包含一个页面");
			}
			for (AipptOutlinePageVO page : section.getPages()) {
				if (page.getPoints().isEmpty()) {
					throw invalid("每个页面至少包含一个要点");
				}
			}
		}
		return outline;
	}

	public void validate(AipptOutlineVO outline) {
		parse(toMarkdown(outline), outline.getTitle(), outline.getCoverSubtitle(), outline.getEndText());
	}

	public String toMarkdown(AipptOutlineVO outline) {
		if (outline == null) {
			throw invalid("大纲内容为空");
		}
		StringBuilder markdown = new StringBuilder();
		requiredText(outline.getTitle(), "演示文稿标题", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH);
		requiredText(outline.getEndText(), "结束语", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH);
		optionalText(outline.getCoverSubtitle(), AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH);
		if (outline.getSections() == null || outline.getSections().isEmpty()) {
			throw invalid("大纲章节不能为空");
		}
		for (AipptOutlineSectionVO section : outline.getSections()) {
			markdown.append("## ")
					.append(requiredText(section.getTitle(), "章节标题", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH))
					.append('\n');
			String description = optionalText(section.getDescription(), AipptConstants.OUTLINE_LONG_TEXT_MAX_LENGTH);
			if (description != null) {
				markdown.append("> ").append(description).append('\n');
			}
			if (section.getPages() == null || section.getPages().isEmpty()) {
				throw invalid("每个章节至少包含一个页面");
			}
			for (AipptOutlinePageVO page : section.getPages()) {
				markdown.append("### ")
						.append(requiredText(page.getTitle(), "页面标题", AipptConstants.OUTLINE_SHORT_TEXT_MAX_LENGTH))
					.append('\n');
				if (page.getPoints() == null || page.getPoints().isEmpty()) {
					throw invalid("每个页面至少包含一个要点");
				}
				for (String point : page.getPoints()) {
					markdown.append("- ")
							.append(requiredText(point, "页面要点", AipptConstants.OUTLINE_LONG_TEXT_MAX_LENGTH))
						.append('\n');
				}
			}
		}
		if (markdown.toString().getBytes(StandardCharsets.UTF_8).length > AipptConstants.OUTLINE_OUTPUT_MAX_BYTES) {
			throw invalid("大纲内容大小超限");
		}
		return markdown.toString();
	}

	public int contentPageCount(AipptOutlineVO outline) {
		if (outline == null || outline.getSections() == null) {
			return 0;
		}
		return outline.getSections().stream().mapToInt(section -> section.getPages() == null ? 0 : section.getPages().size()).sum();
	}

	private String requiredText(String value, String fieldName, int maxLength) {
		String text = StrUtil.trim(value);
		if (StrUtil.isBlank(text)) {
			throw invalid(fieldName + "不能为空");
		}
		if (text.length() > maxLength) {
			throw invalid(fieldName + "长度超限");
		}
		if (LINE_BREAK.matcher(text).find()) {
			throw invalid(fieldName + "不能包含换行");
		}
		return text;
	}

	private String fittedRequiredText(String value, String fieldName, int maxLength) {
		String text = StrUtil.trim(value);
		if (StrUtil.isBlank(text)) {
			throw invalid(fieldName + "不能为空");
		}
		if (LINE_BREAK.matcher(text).find()) {
			throw invalid(fieldName + "不能包含换行");
		}
		return text.length() <= maxLength ? text : StrUtil.sub(text, 0, maxLength);
	}

	private String optionalText(String value, int maxLength) {
		String text = StrUtil.trim(value);
		if (StrUtil.isBlank(text)) {
			return null;
		}
		if (text.length() > maxLength || LINE_BREAK.matcher(text).find()) {
			throw invalid("可选文本长度超限或包含换行");
		}
		return text;
	}

	private AipptBadRequestException invalid(String detail) {
		return new AipptBadRequestException("生成的大纲格式无效：" + detail);
	}

}
