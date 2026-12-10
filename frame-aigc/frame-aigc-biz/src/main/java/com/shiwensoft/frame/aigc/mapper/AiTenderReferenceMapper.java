package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderReferenceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceTypeEnum;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 标书引用资料 Mapper。
 */
@Mapper
public interface AiTenderReferenceMapper extends FrameBaseMapper<AiTenderReferenceEntity> {

	List<AiTenderReferenceEntity> selectByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	AiTenderReferenceEntity selectByIdInProject(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	long countFiles(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	Long sumFileSize(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	long countByStatus(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId,
			@Param("status") AiTenderReferenceStatusEnum status);

	int logicalDeleteDatasets(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	int logicalDelete(@Param("id") Long id, @Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	int updateStatus(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("status") AiTenderReferenceStatusEnum status, @Param("errorMessage") String errorMessage,
			@Param("updateBy") String updateBy);

	boolean existsDataset(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId,
			@Param("datasetId") Long datasetId, @Param("referenceType") AiTenderReferenceTypeEnum referenceType);

}
