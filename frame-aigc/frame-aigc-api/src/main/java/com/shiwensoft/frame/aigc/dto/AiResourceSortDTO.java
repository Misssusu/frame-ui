package com.shiwensoft.frame.aigc.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;

/** 资源分类内的完整排序列表，包含停用资源。 */
@Data
public class AiResourceSortDTO {

	/** 资源类型：agent 专家、team 专家团、ppt 演示模板、poster 海报模板。 */
	@NotBlank
	@Pattern(regexp = "agent|team|ppt|poster")
	private String kind;

	/** 当前租户该类型的全部未删除资源 ID，按目标顺序排列，含停用项且不得重复。 */
	@NotEmpty
	@Size(max = 10000)
	private List<@NotBlank String> ids;

}
