package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * AI 投标 Word 文档导出器。
 */
@Component
public class AiTenderDocxExporter {

	/** 最大导出正文字符数 */
	public static final int MAX_TOTAL_CONTENT_CHARS = 2_000_000;

	private static final int MAX_SECTION_COUNT = 10_000;

	/** 最大导出段落数 */
	public static final int MAX_PARAGRAPH_COUNT = 20_000;

	/** 单个导出段落最大字符数 */
	public static final int MAX_PARAGRAPH_CHARS = 20_000;

	private static final int MAX_HEADING_LEVEL = 9;

	private static final Pattern LINE_SEPARATOR = Pattern.compile("\\R");

	private final MarkdownToDocxRenderer markdownRenderer = new MarkdownToDocxRenderer();

	/**
	 * 将项目章节导出为带标题样式的 DOCX。
	 * @param project 项目
	 * @param sections 章节列表
	 * @param visualAssets 当前启用的信息图资产
	 * @return DOCX 字节
	 */
	public byte[] export(AiTenderProjectEntity project, List<AiTenderSectionEntity> sections,
			List<AiTenderVisualAsset> visualAssets) {
		if (project == null) {
			throw invalid("项目不能为空");
		}
		String projectName = required(project.getProjectName(), "项目名称");
		List<AiTenderSectionEntity> safeSections = CollUtil.emptyIfNull(sections);
		validateContentBounds(projectName, safeSections);
		Map<Long, AiTenderVisualAsset> visualsBySection = CollUtil.emptyIfNull(visualAssets)
			.stream()
			.collect(Collectors.toMap(AiTenderVisualAsset::sectionId, Function.identity(), (left, right) -> right));

		try (XWPFDocument document = new XWPFDocument();
			ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			addHeadingStyles(document);
			addHeading(document, projectName, 1);
			for (AiTenderSectionEntity section : treePreOrder(safeSections)) {
				int sectionHeadingLevel = Math.min(section.getLevel(), 8) + 1;
				addHeading(document, StrUtil.trim(section.getTitle()), sectionHeadingLevel);
				AiTenderVisualAsset visual = visualsBySection.get(section.getId());
				if (StrUtil.isNotEmpty(section.getContentMd())) {
					renderSection(document, section.getContentMd(), sectionHeadingLevel, visual);
				}
				else if (visual != null) {
					addVisual(document, visual);
				}
			}
			document.write(output);
			return output.toByteArray();
		}
		catch (IOException exception) {
			throw new AiTenderDataException("AI 投标文档导出失败", exception);
		}
	}

	private void renderSection(XWPFDocument document, String markdown, int headingLevel,
			AiTenderVisualAsset visual) {
		if (visual == null) {
			markdownRenderer.render(document, markdown, headingLevel);
			return;
		}
		int anchor = StrUtil.isBlank(visual.anchorText()) ? -1 : markdown.indexOf(visual.anchorText());
		if (anchor < 0) {
			markdownRenderer.render(document, markdown, headingLevel);
			addVisual(document, visual);
			return;
		}
		int split = markdown.indexOf('\n', anchor + visual.anchorText().length());
		if (split < 0) {
			markdownRenderer.render(document, markdown, headingLevel);
			addVisual(document, visual);
			return;
		}
		String before = markdown.substring(0, split);
		String after = markdown.substring(split + 1);
		if (StrUtil.isNotBlank(before)) {
			markdownRenderer.render(document, before, headingLevel);
		}
		addVisual(document, visual);
		if (StrUtil.isNotBlank(after)) {
			markdownRenderer.render(document, after, headingLevel);
		}
	}

	private void addVisual(XWPFDocument document, AiTenderVisualAsset visual) {
		if (visual.pngBytes() == null || visual.pngBytes().length == 0) {
			return;
		}
		try {
			BufferedImage image = ImageIO.read(new ByteArrayInputStream(visual.pngBytes()));
			if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
				return;
			}
			double widthPoints = 15.5D * 72D / 2.54D;
			double heightPoints = widthPoints * image.getHeight() / image.getWidth();
			XWPFParagraph imageParagraph = document.createParagraph();
			imageParagraph.setAlignment(org.apache.poi.xwpf.usermodel.ParagraphAlignment.CENTER);
			XWPFRun run = imageParagraph.createRun();
			run.addPicture(new ByteArrayInputStream(visual.pngBytes()), Document.PICTURE_TYPE_PNG,
					StrUtil.blankToDefault(visual.title(), "信息图") + ".png", Units.toEMU(widthPoints),
					Units.toEMU(heightPoints));
			XWPFParagraph caption = document.createParagraph();
			caption.setAlignment(org.apache.poi.xwpf.usermodel.ParagraphAlignment.CENTER);
			XWPFRun captionRun = caption.createRun();
			captionRun.setFontSize(10);
			captionRun.setText(StrUtil.blankToDefault(visual.title(), "信息图"));
		}
		catch (Exception ignored) {
			// 单张图损坏或暂时不可读时跳过，不阻塞正文导出。
		}
	}

	private List<AiTenderSectionEntity> treePreOrder(List<AiTenderSectionEntity> sections) {
		Set<Long> sectionIds = new HashSet<>();
		for (AiTenderSectionEntity section : sections) {
			if (section.getId() == null || !sectionIds.add(section.getId())) {
				throw invalid("章节 ID 不能为空或重复");
			}
		}
		Map<Long, List<AiTenderSectionEntity>> childrenByParent = new HashMap<>();
		for (AiTenderSectionEntity section : sections) {
			Long parentId = sectionIds.contains(section.getParentId()) ? section.getParentId() : null;
			childrenByParent.computeIfAbsent(parentId, ignored -> new ArrayList<>()).add(section);
		}
		Comparator<AiTenderSectionEntity> siblingOrder = Comparator
			.comparing(AiTenderSectionEntity::getSortOrder, Comparator.nullsLast(Integer::compareTo))
			.thenComparing(AiTenderSectionEntity::getCreateTime, Comparator.nullsLast(LocalDateTime::compareTo))
			.thenComparing(AiTenderSectionEntity::getId);
		childrenByParent.values().forEach(children -> children.sort(siblingOrder));
		List<AiTenderSectionEntity> ordered = new ArrayList<>(sections.size());
		appendPreOrder(childrenByParent.get(null), childrenByParent, ordered);
		if (ordered.size() != sections.size()) {
			throw invalid("章节树存在循环引用");
		}
		return ordered;
	}

	private void appendPreOrder(List<AiTenderSectionEntity> sections,
			Map<Long, List<AiTenderSectionEntity>> childrenByParent, List<AiTenderSectionEntity> ordered) {
		for (AiTenderSectionEntity section : CollUtil.emptyIfNull(sections)) {
			ordered.add(section);
			appendPreOrder(childrenByParent.get(section.getId()), childrenByParent, ordered);
		}
	}

	private void validateContentBounds(String projectName, List<AiTenderSectionEntity> sections) {
		if (sections.size() > MAX_SECTION_COUNT) {
			throw invalid("章节数量超限");
		}
		long total = projectName.length();
		long paragraphCount = 1;
		if (total > MAX_TOTAL_CONTENT_CHARS) {
			throw invalid("导出内容总长度不能超过 " + MAX_TOTAL_CONTENT_CHARS + " 个字符");
		}
		validateParagraphLength(projectName);
		for (int index = 0; index < sections.size(); index++) {
			AiTenderSectionEntity section = sections.get(index);
			if (section == null) {
				throw invalid("章节[" + index + "]不能为空");
			}
			String title = required(section.getTitle(), "章节[" + index + "]标题");
			Integer level = section.getLevel();
			if (level == null || level <= 0 || level > 8) {
				throw invalid("章节[" + index + "]层级无效");
			}
			total += title.length();
			paragraphCount++;
			if (section.getContentMd() != null) {
				total += section.getContentMd().length();
				if (StrUtil.isNotEmpty(section.getContentMd())) {
					paragraphCount += lineCount(section.getContentMd());
				}
			}
			if (total > MAX_TOTAL_CONTENT_CHARS) {
				throw invalid("导出内容总长度不能超过 " + MAX_TOTAL_CONTENT_CHARS + " 个字符");
			}
			validateParagraphLength(title);
			if (StrUtil.isNotEmpty(section.getContentMd())) {
				validateParagraphLengths(section.getContentMd());
			}
			if (paragraphCount > MAX_PARAGRAPH_COUNT) {
				throw invalid("导出段落数量不能超过 " + MAX_PARAGRAPH_COUNT + " 个");
			}
		}
	}

	private void validateParagraphLengths(String text) {
		int start = 0;
		Matcher matcher = LINE_SEPARATOR.matcher(text);
		while (matcher.find()) {
			validateParagraphLength(text.substring(start, matcher.start()));
			start = matcher.end();
		}
		validateParagraphLength(text.substring(start));
	}

	private void validateParagraphLength(String text) {
		if (text.length() > MAX_PARAGRAPH_CHARS) {
			throw invalid("导出单段内容长度不能超过 " + MAX_PARAGRAPH_CHARS + " 个字符");
		}
	}

	private void addHeadingStyles(XWPFDocument document) {
		XWPFStyles styles = document.createStyles();
		for (int level = 1; level <= MAX_HEADING_LEVEL; level++) {
			CTStyle style = CTStyle.Factory.newInstance();
			String styleId = "Heading" + level;
			style.setStyleId(styleId);
			style.setType(STStyleType.PARAGRAPH);
			style.addNewName().setVal("heading" + StrUtil.SPACE + level);
			style.addNewBasedOn().setVal("Normal");
			style.addNewNext().setVal("Normal");
			style.addNewUiPriority().setVal(BigInteger.valueOf(9));
			style.addNewQFormat();
			style.addNewPPr().addNewOutlineLvl().setVal(BigInteger.valueOf(level - 1L));
			style.addNewRPr().addNewB();
			styles.addStyle(new XWPFStyle(style));
		}
	}

	private void addHeading(XWPFDocument document, String text, int level) {
		XWPFParagraph paragraph = document.createParagraph();
		paragraph.setStyle("Heading" + level);
		XWPFRun run = paragraph.createRun();
		run.setBold(true);
		run.setFontSize(Math.max(11, 21 - level));
		run.setText(text);
	}

	private int lineCount(String text) {
		int lines = 1;
		Matcher matcher = LINE_SEPARATOR.matcher(text);
		while (matcher.find()) {
			lines++;
		}
		return lines;
	}

	private String required(String value, String fieldName) {
		if (StrUtil.isBlank(value)) {
			throw invalid(fieldName + "不能为空");
		}
		return StrUtil.trim(value);
	}

	private AiTenderDataException invalid(String detail) {
		return new AiTenderDataException("AI 投标文档数据无效：" + detail);
	}

}
