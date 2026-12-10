package com.shiwensoft.frame.aigc.vo;

import lombok.Data;

import java.util.List;

/** 由语义可视化类型解释的结构化视觉数据。 */
@Data
public class AipptVisualDataVO {

	private List<AipptVisualCategoryVO> categories;

	private List<AipptVisualSeriesVO> series;

	private List<AipptVisualNodeVO> nodes;

	private List<AipptVisualEdgeVO> edges;

}
