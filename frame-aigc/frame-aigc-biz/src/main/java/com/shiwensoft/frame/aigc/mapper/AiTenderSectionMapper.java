package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 投标文档章节 Mapper。
 * <p>
 * XML 中的 {@code del_flag = '0'} 与 {@code CommonConstants.STATUS_NORMAL} 保持一致。
 */
@Mapper
public interface AiTenderSectionMapper extends FrameBaseMapper<AiTenderSectionEntity> {

	/**
	 * 查询项目章节。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 章节列表
	 */
	List<AiTenderSectionEntity> selectByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	/**
	 * 查询项目内指定章节。
	 * @param id 章节 ID
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 章节记录
	 */
	AiTenderSectionEntity selectByIdInProject(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	/**
	 * 逻辑删除项目章节。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

}
