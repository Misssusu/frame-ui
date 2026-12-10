package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineParser;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptOutlineParserTests {

	private final AipptOutlineParser parser = new AipptOutlineParser();

	@Test
	void parsesStrictMarkdownHierarchyAndAssignsStableIds() {
		AipptOutlineVO outline = parser.parse(markdown(3), "年度计划", "研发团队", "感谢观看");

		assertThat(outline.getTitle()).isEqualTo("年度计划");
		assertThat(outline.getCoverSubtitle()).isEqualTo("研发团队");
		assertThat(outline.getEndText()).isEqualTo("感谢观看");
		assertThat(outline.getSections()).hasSize(2);
		assertThat(outline.getSections().get(0).getId()).isEqualTo("section-1");
		assertThat(outline.getSections().get(1).getPages().get(1).getId()).isEqualTo("page-3");
	}

	@Test
	void rejectsIllegalHierarchyAndUnscopedText() {
		assertThatThrownBy(() -> parser.parse("### 页面\n- 要点", "标题", null, "结束"))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("所属章节");
		assertThatThrownBy(() -> parser.parse("说明\n## 章节\n### 页面\n- 要点", "标题", null, "结束"))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不支持");
	}

	@Test
	void acceptsReferenceCountMismatchAndRequiresPointsForEveryPage() {
		assertThat(parser.parse(markdown(2), "标题", null, "结束").getSections()).hasSize(2);
		assertThatThrownBy(() -> parser.parse("## 章节\n### 页面", "标题", null, "结束"))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("至少包含一个要点");
	}

	@Test
	void keepsAllGeneratedPagesWhenReferenceCountIsDifferent() {
		AipptOutlineVO outline = parser.parse(markdown(3, 4), "标题", null, "结束");

		assertThat(outline.getSections()).hasSize(3);
		assertThat(outline.getSections()).allSatisfy(section -> assertThat(section.getPages()).hasSize(4));
		assertThat(parser.contentPageCount(outline)).isEqualTo(12);
		assertThat(outline.getSections())
			.flatExtracting(section -> section.getPages())
			.extracting(page -> page.getId())
			.containsExactly("page-1", "page-2", "page-3", "page-4", "page-5", "page-6", "page-7", "page-8", "page-9", "page-10", "page-11", "page-12");
		assertThat(outline.getSections())
			.flatExtracting(section -> section.getPages())
			.flatExtracting(page -> page.getPoints())
			.containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 12)
				.mapToObj(index -> "要点" + index)
				.toList());
	}

	@Test
	void keepsAllSectionsWhenReferenceCountIsDifferent() {
		AipptOutlineVO outline = parser.parse(markdownWithDescriptions(4, 1), "标题", null, "结束");

		assertThat(outline.getSections()).extracting(section -> section.getId())
			.containsExactly("section-1", "section-2", "section-3", "section-4");
		assertThat(outline.getSections()).flatExtracting(section -> section.getPages())
			.extracting(page -> page.getId())
			.containsExactly("page-1", "page-2", "page-3", "page-4");
		assertThat(outline.getSections()).extracting(section -> section.getDescription())
			.containsExactly("简介1", "简介2", "简介3", "简介4");
		assertThat(outline.getSections()).flatExtracting(section -> section.getPages())
			.flatExtracting(page -> page.getPoints())
			.containsExactly("要点1", "要点2", "要点3", "要点4");
	}

	@Test
	void acceptsOneSectionPerPageForTwelvePageOutline() {
		AipptOutlineVO outline = parser.parse(markdown(12, 1), "销售年终报告", null, "感谢观看");

		assertThat(outline.getSections()).hasSize(12);
		assertThat(parser.contentPageCount(outline)).isEqualTo(12);
	}

	@Test
	void keepsAllSectionsWhenModelReturnsMoreThanReferencePageCount() {
		AipptOutlineVO outline = parser.parse(markdown(21, 1), "标题", null, "结束");

		assertThat(outline.getSections()).hasSize(21);
		assertThat(parser.contentPageCount(outline)).isEqualTo(21);
	}

	@Test
	void structureValidationAcceptsReferenceCountMismatch() {
		AipptOutlineVO outline = parser.parse(markdown(3), "标题", null, "结束");
		outline.getSections().get(0).getPages().add(outline.getSections().get(1).getPages().get(0));

		parser.validate(outline);
	}

	@Test
	void editableTextParsingAcceptsReferenceCountMismatchWithoutCompacting() {
		String markdown = markdown(3, 4);

		assertThat(parser.contentPageCount(parser.parseEditableText(markdown, "标题", "副标题", "感谢观看")))
			.isEqualTo(12);
	}

	@Test
	void keepsOutlineTextThatExceedsSlideLayoutCapacity() {
		String description = "简".repeat(61);
		AipptOutlineVO outline = parser.parse("## " + "章".repeat(31) + "\n> " + description
				+ "\n### " + "页".repeat(61) + "\n- " + "点".repeat(121), "标题", null, "结束");

		assertThat(outline.getSections().get(0).getTitle()).hasSize(31);
		assertThat(outline.getSections().get(0).getDescription()).isEqualTo(description);
		assertThat(outline.getSections().get(0).getPages().get(0).getTitle()).hasSize(61);
		assertThat(outline.getSections().get(0).getPages().get(0).getPoints().get(0)).hasSize(121);
	}

	@Test
	void truncatesGeneratedMarkdownFieldsToOutlineContractInsteadOfRejectingTheWholeOutline() {
		AipptOutlineVO outline = parser.parse("## " + "章".repeat(256) + "\n> " + "简".repeat(1001)
				+ "\n### " + "页".repeat(256) + "\n- " + "点".repeat(1001), "标题", null, "结束");

		assertThat(outline.getSections().get(0).getTitle()).hasSize(255);
		assertThat(outline.getSections().get(0).getDescription()).hasSize(1000);
		assertThat(outline.getSections().get(0).getPages().get(0).getTitle()).hasSize(255);
		assertThat(outline.getSections().get(0).getPages().get(0).getPoints().get(0)).hasSize(1000);
	}

	static String markdown(int pages) {
		StringBuilder value = new StringBuilder();
		for (int section = 0; section < 2; section++) {
			value.append("## 章节").append(section + 1).append('\n');
			int start = section * (pages / 2);
			int end = section == 1 ? pages : (section + 1) * (pages / 2);
			for (int page = start; page < end; page++) {
				value.append("### 页面").append(page + 1).append('\n');
				value.append("- 要点").append(page + 1).append('\n');
			}
		}
		return value.toString();
	}

	private static String markdown(int sections, int pagesPerSection) {
		StringBuilder value = new StringBuilder();
		int page = 1;
		for (int section = 1; section <= sections; section++) {
			value.append("## 章节").append(section).append('\n');
			for (int index = 0; index < pagesPerSection; index++, page++) {
				value.append("### 页面").append(page).append('\n');
				value.append("- 要点").append(page).append('\n');
			}
		}
		return value.toString();
	}

	private static String markdownWithDescriptions(int sections, int pagesPerSection) {
		StringBuilder value = new StringBuilder();
		int page = 1;
		for (int section = 1; section <= sections; section++) {
			value.append("## 章节").append(section).append('\n');
			value.append("> 简介").append(section).append('\n');
			for (int index = 0; index < pagesPerSection; index++, page++) {
				value.append("### 页面").append(page).append('\n');
				value.append("- 要点").append(page).append('\n');
			}
		}
		return value.toString();
	}

}
