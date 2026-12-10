package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderReferenceChunkEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 标书项目上传资料切片 Mapper。
 */
@Mapper
public interface AiTenderReferenceChunkMapper extends FrameBaseMapper<AiTenderReferenceChunkEntity> {

	List<AiTenderReferenceChunkEntity> selectReadyByProject(@Param("projectId") Long projectId,
			@Param("tenantId") Long tenantId);

	int logicalDeleteByReference(@Param("referenceId") Long referenceId, @Param("tenantId") Long tenantId);

	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

}
