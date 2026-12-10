package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptContentItemVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptSlideComposerTests {

	private final AipptSlideComposer composer = new AipptSlideComposer();

	@Test
	void composesEveryOutlinePageWithoutDroppingContent() {
		List<AipptSlideVO> result = composer.compose(outline(), List.of(content("第一页"), content("第二页")));

		assertThat(result).hasSize(6);
		assertThat(result).extracting(AipptSlideVO::getIndex).containsExactly(1, 2, 3, 4, 5, 6);
		assertThat(result).filteredOn(slide -> slide.getType() == AipptPageTypeEnum.CONTENT)
			.extracting(AipptSlideVO::getTitle)
			.containsExactly("第一页", "第二页");
	}

	@Test
	void rejectsMissingOrEmptyGeneratedContentInsteadOfSilentlySkippingIt() {
		assertThatThrownBy(() -> composer.compose(outline(), List.of(content("第一页"))))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不完整");

		AipptSlideVO empty = content("第二页");
		empty.setItems(List.of());
		assertThatThrownBy(() -> composer.compose(outline(), List.of(content("第一页"), empty)))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("第 2 个内容页为空");
	}

	@Test
	void fitsLongOutlineTextIntoConcreteSlideLayoutCapacity() {
		AipptOutlineVO outline = outline();
		AipptOutlineSectionVO section = outline.getSections().get(0);
		section.setTitle("章".repeat(80));
		section.setDescription("简".repeat(180));
		section.getPages().get(0).setTitle("页".repeat(100));

		List<AipptSlideVO> result = composer.compose(outline, List.of(content("第一页"), content("第二页")));

		AipptSlideVO contents = result.get(1);
		AipptSlideVO transition = result.get(2);
		AipptSlideVO firstContent = result.get(3);
		assertThat(contents.getItems().get(0).getTitle()).hasSize(30);
		assertThat(contents.getItems().get(0).getText()).hasSize(60);
		assertThat(transition.getTitle()).hasSize(60);
		assertThat(transition.getText()).hasSize(120);
		assertThat(firstContent.getTitle()).hasSize(60);
	}

	@Test
	void paginatesContentsWithoutDroppingSectionsBeyondTemplateCapacity() {
		AipptOutlineVO outline = outline();
		List<AipptOutlineSectionVO> sections = new ArrayList<>();
		List<AipptSlideVO> generated = new ArrayList<>();
		for (int index = 1; index <= 7; index++) {
			AipptOutlinePageVO page = new AipptOutlinePageVO();
			page.setTitle("页面" + index);
			page.setPoints(List.of("要点" + index));
			AipptOutlineSectionVO section = new AipptOutlineSectionVO();
			section.setTitle("章节" + index);
			section.setDescription("章节说明" + index);
			section.setPages(List.of(page));
			sections.add(section);
			generated.add(content("页面" + index));
		}
		outline.setSections(sections);

		List<AipptSlideVO> result = composer.compose(outline, generated);

		List<AipptSlideVO> contents = result.stream()
			.filter(slide -> slide.getType() == AipptPageTypeEnum.CONTENTS).toList();
		assertThat(contents).hasSize(2);
		assertThat(contents).extracting(slide -> slide.getItems().size()).containsExactly(6, 1);
		assertThat(contents).flatExtracting(AipptSlideVO::getItems)
			.extracting(AipptContentItemVO::getTitle)
			.containsExactly("章节1", "章节2", "章节3", "章节4", "章节5", "章节6", "章节7");
	}

	private AipptOutlineVO outline() {
		AipptOutlinePageVO first = new AipptOutlinePageVO();
		first.setTitle("第一页");
		first.setPoints(List.of("要点一"));
		AipptOutlinePageVO second = new AipptOutlinePageVO();
		second.setTitle("第二页");
		second.setPoints(List.of("要点二"));
		AipptOutlineSectionVO section = new AipptOutlineSectionVO();
		section.setTitle("第一章");
		section.setDescription("章节说明");
		section.setPages(List.of(first, second));
		AipptOutlineVO outline = new AipptOutlineVO();
		outline.setTitle("年度报告");
		outline.setCoverSubtitle("销售团队");
		outline.setEndText("感谢观看");
		outline.setSections(List.of(section));
		return outline;
	}

	private AipptSlideVO content(String title) {
		AipptContentItemVO item = new AipptContentItemVO();
		item.setTitle(title);
		item.setText("正文");
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.TEXT);
		visual.setReason("纯文字更适合当前内容");
		visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
		AipptSlideVO slide = new AipptSlideVO();
		slide.setItems(List.of(item));
		slide.setVisual(visual);
		return slide;
	}

}
