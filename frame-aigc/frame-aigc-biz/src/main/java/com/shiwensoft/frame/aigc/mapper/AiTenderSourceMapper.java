package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiTenderSourceEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 投标源文件 Mapper。
 * <p>
 * XML 中的 {@code del_flag = '0'} 与 {@code CommonConstants.STATUS_NORMAL} 保持一致。
 */
@Mapper
public interface AiTenderSourceMapper extends FrameBaseMapper<AiTenderSourceEntity> {

	/**
	 * 查询项目最新源文件。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 最新源文件
	 */
	AiTenderSourceEntity selectLatest(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

	/**
	 * 逻辑删除项目源文件。
	 * @param projectId 项目 ID
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int logicalDeleteByProject(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

}
