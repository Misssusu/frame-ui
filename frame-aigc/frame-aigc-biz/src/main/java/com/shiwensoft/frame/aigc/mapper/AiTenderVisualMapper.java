package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderVisualStatusEnum;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 标书信息图 Mapper。
 */
@Mapper
public interface AiTenderVisualMapper extends FrameBaseMapper<AiTenderVisualEntity> {

	List<AiTenderVisualEntity> selectVisibleByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	List<AiTenderVisualEntity> selectEnabledByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	AiTenderVisualEntity selectByIdInProject(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	AiTenderVisualEntity selectNextGenerating(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	int logicalDiscardBySection(@Param("projectId") Long projectId, @Param("sectionId") Long sectionId,
			@Param("tenantId") Long tenantId);

	int logicalDiscardById(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	int updateStatus(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId, @Param("status") AiTenderVisualStatusEnum status,
			@Param("errorMessage") String errorMessage, @Param("updateBy") String updateBy);

}
