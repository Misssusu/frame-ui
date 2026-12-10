package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 演示文稿项目 Mapper。
 */
@Mapper
public interface AipptProjectMapper extends FrameBaseMapper<AipptProjectEntity> {

	IPage<AipptProjectEntity> selectProjectPage(Page<AipptProjectEntity> page, @Param("title") String title,
			@Param("status") AipptProjectStatusEnum status, @Param("tenantId") Long tenantId,
			@Param("dataScope") DataScope dataScope);

	AipptProjectEntity selectInScope(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("dataScope") DataScope dataScope);

	AipptProjectEntity selectCurrentInTenantForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

	int updateOutlineDraft(@Param("project") AipptProjectEntity project, @Param("id") Long id,
			@Param("tenantId") Long tenantId);

	int commitSlidesGeneration(@Param("project") AipptProjectEntity project, @Param("id") Long id,
			@Param("tenantId") Long tenantId);

	int updateVisualReview(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("projectVersion") Integer projectVersion, @Param("slidesContent") String slidesContent,
			@Param("updateBy") String updateBy);

	int logicalDelete(@Param("id") Long id, @Param("tenantId") Long tenantId);

	int registerDocument(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("projectVersion") Integer projectVersion, @Param("documentUrl") String documentUrl,
			@Param("documentKey") String documentKey, @Param("coverUrl") String coverUrl,
			@Param("updateBy") String updateBy);

	int updateCover(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("documentKey") String documentKey, @Param("coverUrl") String coverUrl,
			@Param("updateBy") String updateBy);

	@InterceptorIgnore(tenantLine = "true")
	AipptProjectEntity selectByDocumentKey(@Param("documentKey") String documentKey);

	@InterceptorIgnore(tenantLine = "true")
	int updateDocumentFromCallback(@Param("id") Long id, @Param("oldKey") String oldKey,
			@Param("documentUrl") String documentUrl, @Param("newKey") String newKey,
			@Param("coverUrl") String coverUrl);

}
