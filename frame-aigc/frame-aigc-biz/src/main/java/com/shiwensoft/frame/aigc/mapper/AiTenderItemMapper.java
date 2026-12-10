package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderItemEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 投标结构化条目 Mapper。
 * <p>
 * XML 中的 {@code del_flag = '0'} 与 {@code CommonConstants.STATUS_NORMAL} 保持一致。
 */
@Mapper
public interface AiTenderItemMapper extends FrameBaseMapper<AiTenderItemEntity> {

	/**
	 * 查询项目结构化条目。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 条目列表
	 */
	List<AiTenderItemEntity> selectByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	/**
	 * 逻辑删除项目全部条目。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	/**
	 * 按类型逻辑删除项目条目。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @param types 条目类型
	 * @return 影响行数
	 */
	int logicalDeleteByProjectAndTypes(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId,
			@Param("types") List<AiTenderItemTypeEnum> types);

}
