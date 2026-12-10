package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptContentItemVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualCategoryVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualDataVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualEdgeVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualNodeVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualSeriesVO;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * AI 演示文稿逐页与整批结构校验器。
 */
@Component
public class AipptSlidesValidator {

	public void validateSlide(AipptSlideVO slide) {
		if (slide == null || slide.getIndex() == null || slide.getIndex() <= 0) {
			throw invalid("页面 index 必须为正整数");
		}
		if (slide.getType() == null) {
			throw invalid("页面 type 不能为空");
		}
		requiredText(slide.getTitle(), slide.getIndex(), "页面标题");
		switch (slide.getType()) {
			case COVER, TRANSITION -> {
				requiredText(slide.getText(), slide.getIndex(), "页面正文");
				requireNoItems(slide);
			}
			case CONTENTS -> {
				requireEmptyText(slide);
				validateItems(slide.getItems(), "CONTENTS", slide.getIndex());
			}
			case CONTENT -> {
				requireEmptyText(slide);
				validateItems(slide.getItems(), "CONTENT", slide.getIndex());
				validateVisual(slide.getVisual(), slide.getIndex());
			}
			case END -> {
				requireEmptyText(slide);
				requireNoItems(slide);
			}
		}
		if (slide.getType() != AipptPageTypeEnum.CONTENT && slide.getVisual() != null) {
			throw invalid(slide.getType() + " 页不能包含可视化计划");
		}
	}

	private void validateVisual(AipptVisualPlanVO visual, int pageNumber) {
		if (visual == null || visual.getKind() == null) throw invalid("第 " + pageNumber + " 页缺少可视化计划");
		requiredText(visual.getReason(), pageNumber, "可视化适用性说明");
		if (visual.getKind() == AipptVisualKindEnum.TEXT) {
			if (visual.getData() != null) throw invalid("纯文字页不能包含可视化数据");
			if (visual.getReviewStatus() != AipptVisualReviewStatusEnum.NOT_REQUIRED) {
				throw invalid("纯文字页审阅状态无效");
			}
			return;
		}
		if (visual.getData() == null) throw invalid("可视化页 data 不能为空");
		if (visual.getKind().isChart()) validateChart(visual.getData());
		else if (visual.getKind().isFlow()) validateFlow(visual.getData());
		else validateInfographic(visual.getData());
		validateReviewState(visual);
	}

	private void validateChart(AipptVisualDataVO data) {
		requireAbsent(data.getNodes(), "数据图表不能包含节点");
		requireAbsent(data.getEdges(), "数据图表不能包含连线");
		List<AipptVisualCategoryVO> categories = data.getCategories();
		if (categories == null || categories.isEmpty()) {
			throw invalid("图表类别不能为空");
		}
		for (AipptVisualCategoryVO category : categories) {
			if (category == null) throw invalid("图表类别不能为空");
			requiredShortText(category.getLabel(), "图表类别");
			requiredShortText(category.getSourceRef(), "图表类别依据");
		}
		List<AipptVisualSeriesVO> series = data.getSeries();
		if (series == null || series.isEmpty()) {
			throw invalid("数据图表系列不能为空");
		}
		for (AipptVisualSeriesVO item : series) {
			if (item == null || StrUtil.isBlank(item.getName())) throw invalid("图表系列名称不能为空");
			if (item.getValues() == null) throw invalid("图表数值不能为空");
			if (item.getSourceRefs() == null) throw invalid("图表数值依据不能为空");
			if (item.getValues().stream().anyMatch(Objects::isNull)) throw invalid("图表数值不能为空");
			item.getSourceRefs().forEach(reference -> requiredShortText(reference, "图表数值依据"));
		}
	}

	private void validateFlow(AipptVisualDataVO data) {
		requireAbsent(data.getCategories(), "流程图不能包含图表类别");
		requireAbsent(data.getSeries(), "流程图不能包含图表系列");
		validateGraph(data);
	}

	private void validateInfographic(AipptVisualDataVO data) {
		requireAbsent(data.getCategories(), "信息图不能包含图表类别");
		requireAbsent(data.getSeries(), "信息图不能包含图表系列");
		validateGraph(data);
	}

	private void validateGraph(AipptVisualDataVO data) {
		List<AipptVisualNodeVO> nodes = data.getNodes();
		List<AipptVisualEdgeVO> edges = data.getEdges() == null ? List.of() : data.getEdges();
		if (nodes == null || nodes.isEmpty()) throw invalid("可视化节点不能为空");
		Set<String> ids = new HashSet<>();
		for (AipptVisualNodeVO node : nodes) {
			if (node == null) throw invalid("可视化节点不能为空");
			requiredShortText(node.getId(), "节点ID");
			requiredShortText(node.getLabel(), "节点名称");
			requiredShortText(node.getSourceRef(), "节点依据");
			if (!ids.add(node.getId())) throw invalid("节点ID必须唯一");
		}
		Set<String> edgeKeys = new HashSet<>();
		for (AipptVisualEdgeVO edge : edges) {
			if (edge == null || !ids.contains(edge.getFrom()) || !ids.contains(edge.getTo()) || Objects.equals(edge.getFrom(), edge.getTo())) {
				throw invalid("可视化连线必须引用两个不同的有效节点");
			}
			if (!edgeKeys.add(edge.getFrom() + "\u0000" + edge.getTo())) throw invalid("可视化连线不能重复");
			requiredShortText(edge.getSourceRef(), "连线依据");
		}
	}

	private void validateReviewState(AipptVisualPlanVO visual) {
		boolean infographic = visual.getKind().isInfographic();
		if (!infographic && visual.getReviewStatus() != AipptVisualReviewStatusEnum.NOT_REQUIRED) throw invalid("原生可视化不需要视觉审阅");
		if (infographic && visual.getReviewStatus() == AipptVisualReviewStatusEnum.NOT_REQUIRED) throw invalid("渲染型信息图必须经过视觉审阅");
		if (!infographic && StrUtil.isNotBlank(visual.getSyntax())) throw invalid("只有渲染型信息图可以保存生成语法");
	}

	private void requireAbsent(List<?> values, String message) {
		if (values != null && !values.isEmpty()) throw invalid(message);
	}

	private void requiredShortText(String value, String fieldName) {
		if (StrUtil.isBlank(value)) throw invalid(fieldName + "不能为空");
	}

	private void validateItems(List<AipptContentItemVO> items, String pageType, int pageNumber) {
		if (items == null || items.isEmpty()) {
			throw invalid(pageType + " 页内容项不能为空");
		}
		for (int index = 0; index < items.size(); index++) {
			AipptContentItemVO item = items.get(index);
			if (item == null) {
				throw invalid(pageType + " 页内容项不能为空");
			}
			String itemLocation = "第 " + (index + 1) + " 个内容项";
			requiredText(item.getTitle(), pageNumber, itemLocation + "标题");
			requiredText(item.getText(), pageNumber, itemLocation + "正文");
		}
	}

	private void requireEmptyText(AipptSlideVO slide) {
		if (slide.getText() != null) {
			throw invalid(slide.getType() + " 页不能包含自由正文");
		}
	}

	private void requireNoItems(AipptSlideVO slide) {
		if (slide.getItems() != null) {
			throw invalid(slide.getType() + " 页不能包含内容项");
		}
	}

	public void validateBatch(List<AipptSlideVO> slides) {
		if (slides == null || slides.size() < 5) {
			throw invalid("至少需要封面、目录、章节过渡、内容页和结束页");
		}
		Map<AipptPageTypeEnum, Integer> typeCounts = new EnumMap<>(AipptPageTypeEnum.class);
		Set<Integer> indexes = new HashSet<>();
		for (int position = 0; position < slides.size(); position++) {
			AipptSlideVO slide = slides.get(position);
			validateSlide(slide);
			if (!indexes.add(slide.getIndex()) || slide.getIndex() != position + 1) {
				throw invalid("页面 index 必须从 1 开始唯一且连续");
			}
			typeCounts.merge(slide.getType(), 1, Integer::sum);
		}
		if (slides.get(0).getType() != AipptPageTypeEnum.COVER
				|| slides.get(1).getType() != AipptPageTypeEnum.CONTENTS
				|| slides.get(slides.size() - 1).getType() != AipptPageTypeEnum.END) {
			throw invalid("页面顺序必须为封面、目录、中间内容、结束页");
		}
		if (typeCounts.getOrDefault(AipptPageTypeEnum.COVER, 0) != 1
				|| typeCounts.getOrDefault(AipptPageTypeEnum.CONTENTS, 0) < 1
				|| typeCounts.getOrDefault(AipptPageTypeEnum.END, 0) != 1) {
			throw invalid("COVER、END 必须各出现一次且至少包含一页 CONTENTS");
		}
		if (typeCounts.getOrDefault(AipptPageTypeEnum.TRANSITION, 0) < 1
				|| typeCounts.getOrDefault(AipptPageTypeEnum.CONTENT, 0) < 1) {
			throw invalid("TRANSITION 和 CONTENT 必须至少各出现一次");
		}
		int bodyStart = 1;
		while (bodyStart < slides.size() - 1
				&& slides.get(bodyStart).getType() == AipptPageTypeEnum.CONTENTS) {
			bodyStart++;
		}
		for (int index = bodyStart; index < slides.size() - 1; index++) {
			AipptPageTypeEnum type = slides.get(index).getType();
			if (type != AipptPageTypeEnum.TRANSITION && type != AipptPageTypeEnum.CONTENT) {
				throw invalid("中间页面只能是 TRANSITION 或 CONTENT");
			}
		}
	}

	private void requiredText(String value, int pageNumber, String fieldName) {
		String location = "第 " + pageNumber + " 页" + fieldName;
		if (StrUtil.isBlank(value)) {
			throw invalid(location + "不能为空");
		}
	}

	private AipptBadRequestException invalid(String detail) {
		return new AipptBadRequestException("生成的幻灯片格式无效：" + detail);
	}

}
