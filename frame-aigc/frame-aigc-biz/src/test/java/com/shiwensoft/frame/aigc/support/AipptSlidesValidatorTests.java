package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesValidator;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptContentItemVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualCategoryVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualDataVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualEdgeVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualNodeVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualSeriesVO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptSlidesValidatorTests {

	private final AipptSlidesValidator validator = new AipptSlidesValidator();

	@Test
	void acceptsOrderedBatchContainingAllFiveTypesWithoutExpectedCount() {
		assertThatCode(() -> validator.validateBatch(validSlides())).doesNotThrowAnyException();
	}

	@Test
	void rejectsIndexCountTypeCompositionAndOrderViolations() {
		List<AipptSlideVO> duplicateIndex = validSlides();
		duplicateIndex.get(3).setIndex(3);
		assertInvalid(duplicateIndex, "唯一且连续");

		List<AipptSlideVO> missingTransition = validSlides();
		missingTransition.get(2).setType(AipptPageTypeEnum.CONTENT);
		missingTransition.get(2).setItems(List.of(item("标题", "正文")));
		missingTransition.get(2).setText(null);
		missingTransition.get(2).setVisual(textVisual());
		assertInvalid(missingTransition, "至少各出现一次");

		List<AipptSlideVO> wrongOrder = validSlides();
		wrongOrder.get(0).setType(AipptPageTypeEnum.TRANSITION);
		assertInvalid(wrongOrder, "页面顺序");
	}

	@Test
	void contentItemsMustContainAtLeastOneCompleteEntry() {
		AipptSlideVO content = slide(1, AipptPageTypeEnum.CONTENT);
		content.setText(null);
		content.setItems(List.of());
		assertThatThrownBy(() -> validator.validateSlide(content))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("内容项不能为空");

		content.setItems(List.of(item("", "正文")));
		assertThatThrownBy(() -> validator.validateSlide(content))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("内容项标题");
	}

	@Test
	void doesNotRejectGeneratedContentByItemCount() {
		AipptSlideVO content = slide(4, AipptPageTypeEnum.CONTENT);
		content.setText(null);
		content.setItems(List.of(item("收入", "12,800万元"), item("毛利率", "48%"), item("新增客户", "186家"),
				item("续约率", "91%"), item("回款周期", "58天")));
		content.setVisual(textVisual());

		assertThatCode(() -> validator.validateSlide(content)).doesNotThrowAnyException();
	}

	@Test
	void doesNotRejectGeneratedVisualBySeriesOrNodeCount() {
		AipptSlideVO chart = chartSlide(List.of(new BigDecimal("30"), new BigDecimal("40")),
				List.of("一季度收入约三十万元", "二季度收入四十万元"));
		AipptVisualSeriesVO series = chart.getVisual().getData().getSeries().get(0);
		series.setSourceRefs(List.of("一季度收入约三十万元"));
		chart.getVisual().getData().setSeries(List.of(series, series, series, series));
		assertThatCode(() -> validator.validateSlide(chart)).doesNotThrowAnyException();

		AipptVisualDataVO data = new AipptVisualDataVO();
		List<AipptVisualNodeVO> nodes = new ArrayList<>();
		for (int index = 0; index < 13; index++) {
			nodes.add(node("node-" + index, "节点" + index));
		}
		data.setNodes(nodes);
		data.setEdges(List.of());
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.RELATION_NETWORK);
		visual.setReason("关系网络有助于理解节点关系");
		visual.setData(data);
		visual.setReviewStatus(AipptVisualReviewStatusEnum.PENDING);
		AipptSlideVO relation = slide(4, AipptPageTypeEnum.CONTENT);
		relation.setText(null);
		relation.setItems(List.of(item("关系网络", "节点关系")));
		relation.setVisual(visual);

		assertThatCode(() -> validator.validateSlide(relation)).doesNotThrowAnyException();
	}

	@Test
	void doesNotRejectContentsByItemCount() {
		AipptSlideVO contents = slide(2, AipptPageTypeEnum.CONTENTS);
		contents.setText(null);
		contents.setItems(List.of(item("第一章", "说明"), item("第二章", "说明"), item("第三章", "说明"),
				item("第四章", "说明"), item("第五章", "说明"), item("第六章", "说明"), item("第七章", "说明")));

		assertThatCode(() -> validator.validateSlide(contents)).doesNotThrowAnyException();
	}

	@Test
	void doesNotRejectGeneratedTextByLength() {
		AipptSlideVO content = slide(4, AipptPageTypeEnum.CONTENT);
		content.setText(null);
		content.setItems(List.of(item("超".repeat(31), "正文")));
		content.setVisual(textVisual());

		assertThatCode(() -> validator.validateSlide(content)).doesNotThrowAnyException();
	}

	@Test
	void forbiddenFieldsMustBeNullRatherThanEmptyValues() {
		AipptSlideVO contents = slide(2, AipptPageTypeEnum.CONTENTS);
		contents.setItems(List.of(item("章节", "说明")));
		contents.setText("");
		assertThatThrownBy(() -> validator.validateSlide(contents))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含自由正文");
		contents.setText("   ");
		assertThatThrownBy(() -> validator.validateSlide(contents))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含自由正文");

		AipptSlideVO cover = slide(1, AipptPageTypeEnum.COVER);
		cover.setItems(List.of());
		assertThatThrownBy(() -> validator.validateSlide(cover))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含内容项");

		AipptSlideVO transition = slide(3, AipptPageTypeEnum.TRANSITION);
		transition.setItems(List.of());
		assertThatThrownBy(() -> validator.validateSlide(transition))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含内容项");

		AipptSlideVO end = slide(8, AipptPageTypeEnum.END);
		end.setText("");
		assertThatThrownBy(() -> validator.validateSlide(end))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含自由正文");
		end.setText(null);
		end.setItems(List.of());
		assertThatThrownBy(() -> validator.validateSlide(end))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("不能包含内容项");
	}

	@Test
	void generatedBranchTopologyCountDoesNotBlockValidation() {
		AipptSlideVO valid = branchSlide(false);
		assertThatCode(() -> validator.validateSlide(valid)).doesNotThrowAnyException();

		AipptSlideVO disconnected = branchSlide(true);
		assertThatCode(() -> validator.validateSlide(disconnected)).doesNotThrowAnyException();
	}

	private void assertInvalid(List<AipptSlideVO> slides, String message) {
		assertThatThrownBy(() -> validator.validateBatch(slides))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining(message);
	}

	static List<AipptSlideVO> validSlides() {
		List<AipptSlideVO> slides = new ArrayList<>();
		slides.add(slide(1, AipptPageTypeEnum.COVER));
		AipptSlideVO contents = slide(2, AipptPageTypeEnum.CONTENTS);
		contents.setText(null);
		contents.setItems(List.of(item("章节一", "目标"), item("章节二", "行动")));
		slides.add(contents);
		slides.add(slide(3, AipptPageTypeEnum.TRANSITION));
		for (int index = 4; index <= 7; index++) {
			AipptSlideVO content = slide(index, AipptPageTypeEnum.CONTENT);
			content.setText(null);
			content.setItems(List.of(item("要点" + index, "正文" + index)));
			content.setVisual(textVisual());
			slides.add(content);
		}
		AipptSlideVO end = slide(8, AipptPageTypeEnum.END);
		end.setText(null);
		slides.add(end);
		return slides;
	}

	static AipptSlideVO slide(int index, AipptPageTypeEnum type) {
		AipptSlideVO slide = new AipptSlideVO();
		slide.setIndex(index);
		slide.setType(type);
		slide.setTitle("页面" + index);
		slide.setText("正文" + index);
		return slide;
	}

	static AipptContentItemVO item(String title, String text) {
		AipptContentItemVO item = new AipptContentItemVO();
		item.setTitle(title);
		item.setText(text);
		return item;
	}

	static AipptVisualPlanVO textVisual() {
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.TEXT);
		visual.setReason("可视化不会明显提升理解");
		visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
		return visual;
	}

	private AipptSlideVO flowSlide(String nodeEvidence, String edgeEvidence) {
		AipptVisualNodeVO start = new AipptVisualNodeVO();
		start.setId("start");
		start.setLabel("需求受理");
		start.setSourceRef(nodeEvidence);
		AipptVisualNodeVO review = new AipptVisualNodeVO();
		review.setId("review");
		review.setLabel("方案评审");
		review.setSourceRef("需求受理→方案评审");
		AipptVisualEdgeVO edge = new AipptVisualEdgeVO();
		edge.setFrom("start");
		edge.setTo("review");
		edge.setSourceRef(edgeEvidence);
		AipptVisualDataVO data = new AipptVisualDataVO();
		data.setNodes(List.of(start, review));
		data.setEdges(List.of(edge));
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.SEQUENCE_FLOW);
		visual.setReason("线性流程能明显提升理解");
		visual.setData(data);
		visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
		AipptSlideVO slide = slide(4, AipptPageTypeEnum.CONTENT);
		slide.setText(null);
		slide.setItems(List.of(item("标准交付流程", "需求受理→方案评审")));
		slide.setVisual(visual);
		return slide;
	}

	private AipptSlideVO chartSlide(List<BigDecimal> values, List<String> references) {
		AipptVisualCategoryVO first = new AipptVisualCategoryVO();
		first.setLabel("一季度");
		first.setSourceRef("一季度收入约三十万元");
		AipptVisualCategoryVO second = new AipptVisualCategoryVO();
		second.setLabel("二季度");
		second.setSourceRef("二季度收入四十万元");
		AipptVisualSeriesVO series = new AipptVisualSeriesVO();
		series.setName("模型概括的营收趋势");
		series.setValues(values);
		series.setSourceRefs(references);
		AipptVisualDataVO data = new AipptVisualDataVO();
		data.setCategories(List.of(first, second));
		data.setSeries(List.of(series));
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.TREND);
		visual.setReason("趋势图有助于比较季度变化");
		visual.setData(data);
		visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
		AipptSlideVO slide = slide(4, AipptPageTypeEnum.CONTENT);
		slide.setText(null);
		slide.setItems(List.of(item("季度收入", "一季度三十万元，二季度四十万元")));
		slide.setVisual(visual);
		return slide;
	}

	private AipptSlideVO branchSlide(boolean disconnected) {
		AipptVisualNodeVO decision = node("decision", "是否达标");
		AipptVisualNodeVO yes = node("yes", "继续执行");
		AipptVisualNodeVO no = node("no", "调整方案");
		List<AipptVisualNodeVO> nodes = new ArrayList<>(List.of(decision, yes, no));
		if (disconnected) nodes.add(node("orphan", "独立复盘"));
		AipptVisualDataVO data = new AipptVisualDataVO();
		data.setNodes(nodes);
		data.setEdges(List.of(edge("decision", "yes"), edge("decision", "no")));
		AipptVisualPlanVO visual = new AipptVisualPlanVO();
		visual.setKind(AipptVisualKindEnum.BRANCH_FLOW);
		visual.setReason("分支条件有助于理解决策路径");
		visual.setData(data);
		visual.setReviewStatus(AipptVisualReviewStatusEnum.NOT_REQUIRED);
		AipptSlideVO slide = slide(4, AipptPageTypeEnum.CONTENT);
		slide.setText(null);
		slide.setItems(List.of(item("决策流程", "是否达标后继续执行或调整方案")));
		slide.setVisual(visual);
		return slide;
	}

	private AipptVisualNodeVO node(String id, String label) {
		AipptVisualNodeVO node = new AipptVisualNodeVO();
		node.setId(id);
		node.setLabel(label);
		node.setSourceRef(label);
		return node;
	}

	private AipptVisualEdgeVO edge(String from, String to) {
		AipptVisualEdgeVO edge = new AipptVisualEdgeVO();
		edge.setFrom(from);
		edge.setTo(to);
		edge.setSourceRef(from + "→" + to);
		return edge;
	}

}
