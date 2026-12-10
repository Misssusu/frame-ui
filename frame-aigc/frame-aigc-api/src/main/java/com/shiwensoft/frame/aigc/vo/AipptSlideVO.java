package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * AI 演示文稿幻灯片
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿幻灯片")
public class AipptSlideVO {

	/** 页面序号 */
	@Schema(description = "页面序号")
	private Integer index;

	/** 页面类型 */
	@Schema(description = "页面类型")
	private AipptPageTypeEnum type;

	/** 页面标题 */
	@Schema(description = "页面标题")
	private String title;

	/** 页面正文 */
	@Schema(description = "页面正文")
	private String text;

	/** 页面内容项 */
	@Schema(description = "页面内容项")
	private List<AipptContentItemVO> items;

	/** 页面可视化计划，仅 CONTENT 页面使用 */
	@Schema(description = "页面可视化计划")
	private AipptVisualPlanVO visual;

}
