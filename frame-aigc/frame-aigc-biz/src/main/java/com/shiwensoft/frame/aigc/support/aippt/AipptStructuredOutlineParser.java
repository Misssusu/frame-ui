package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.dto.AipptOutlineGenerateDTO;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 演示文稿结构化大纲解析器。
 */
@Component
public class AipptStructuredOutlineParser {

	private final ObjectReader reader;

	private final AipptOutlineParser outlineParser;

	public AipptStructuredOutlineParser(ObjectMapper objectMapper, AipptOutlineParser outlineParser) {
		this.reader = objectMapper.copy()
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
			.readerFor(GeneratedOutline.class)
			.with(StreamReadFeature.STRICT_DUPLICATE_DETECTION);
		this.outlineParser = outlineParser;
	}

	/**
	 * 修复并解析模型结构化大纲，转换为现有 Markdown 协议。
	 * @param output 模型原始输出
	 * @param dto 大纲生成参数
	 * @return 可编辑 Markdown 大纲
	 */
	public String parseToMarkdown(String output, AipptOutlineGenerateDTO dto) {
		String repaired = repair(output);
		try {
			GeneratedOutline generated = reader.readValue(repaired);
			AipptOutlineVO outline = toOutline(generated, dto);
			return outlineParser.toMarkdown(outline);
		}
		catch (AipptBadRequestException exception) {
			throw exception;
		}
		catch (JsonProcessingException exception) {
			throw invalid("JSON 无法解析或包含未定义字段", exception);
		}
	}

	private AipptOutlineVO toOutline(GeneratedOutline generated, AipptOutlineGenerateDTO dto) {
		if (generated == null || CollUtil.isEmpty(generated.sections())) {
			throw invalid("章节不能为空");
		}
		AipptOutlineVO outline = new AipptOutlineVO();
		outline.setTitle(dto.getTitle());
		outline.setCoverSubtitle(dto.getCoverSubtitle());
		outline.setEndText(dto.getEndText());
		List<AipptOutlineSectionVO> sections = new ArrayList<>(generated.sections().size());
		int pageIndex = 0;
		for (int sectionIndex = 0; sectionIndex < generated.sections().size(); sectionIndex++) {
			GeneratedSection source = generated.sections().get(sectionIndex);
			if (source == null || CollUtil.isEmpty(source.pages())) {
				throw invalid("每个章节至少包含一个页面");
			}
			AipptOutlineSectionVO section = new AipptOutlineSectionVO();
			section.setId("section-" + (sectionIndex + 1));
			section.setTitle(source.title());
			section.setDescription(source.description());
			List<AipptOutlinePageVO> pages = new ArrayList<>(source.pages().size());
			for (GeneratedPage sourcePage : source.pages()) {
				if (sourcePage == null || CollUtil.isEmpty(sourcePage.points())) {
					throw invalid("每个页面至少包含一个要点");
				}
				AipptOutlinePageVO page = new AipptOutlinePageVO();
				page.setId("page-" + (++pageIndex));
				page.setTitle(sourcePage.title());
				page.setPoints(sourcePage.points());
				pages.add(page);
			}
			section.setPages(pages);
			sections.add(section);
		}
		outline.setSections(sections);
		return outline;
	}

	private String repair(String output) {
		if (StrUtil.isBlank(output)) {
			throw invalid("结构化输出为空");
		}
		validateSize(output);
		try {
			String repaired = StrUtil.trim(JSONRepairUtil.repair(StrUtil.trim(output)));
			if (StrUtil.isBlank(repaired)) {
				throw invalid("JSON 修复结果为空");
			}
			validateSize(repaired);
			return repaired;
		}
		catch (AipptBadRequestException exception) {
			throw exception;
		}
		catch (RuntimeException exception) {
			throw invalid("JSON 无法修复", exception);
		}
	}

	private void validateSize(String output) {
		if (output.getBytes(StandardCharsets.UTF_8).length > AipptConstants.OUTLINE_OUTPUT_MAX_BYTES) {
			throw invalid("大纲内容大小超限");
		}
	}

	private AipptBadRequestException invalid(String detail) {
		return new AipptBadRequestException("生成的大纲格式无效：" + detail);
	}

	private AipptBadRequestException invalid(String detail, Throwable cause) {
		return new AipptBadRequestException("生成的大纲格式无效：" + detail, cause);
	}

	private record GeneratedOutline(List<GeneratedSection> sections) {
	}

	private record GeneratedSection(String title, String description, List<GeneratedPage> pages) {
	}

	private record GeneratedPage(String title, List<String> points) {
	}

}
