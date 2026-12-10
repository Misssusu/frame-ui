package com.shiwensoft.frame.aigc.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 图表系列及逐值依据。 */
@Data
public class AipptVisualSeriesVO {

	private String name;

	private List<BigDecimal> values;

	private List<String> sourceRefs;

}
