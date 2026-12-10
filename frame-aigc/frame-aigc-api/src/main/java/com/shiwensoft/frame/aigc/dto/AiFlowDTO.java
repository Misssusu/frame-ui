package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * AI流程数据传输对象。
 *
 * @author frame
 * @date 2026-04-24
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AiFlowDTO extends AiFlowEntity {

	/**
	 * 可见用户列表。更新时 null 表示保留原设置，空列表表示全部内部用户可见。
	 */
	private List<AiDatasetEntityDTO.VisibleUser> visibleUsers;

}
