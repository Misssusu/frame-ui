package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectTypeEnum;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 投标项目 Mapper。
 * <p>
 * XML 中的 {@code del_flag = '0'} 与 {@code CommonConstants.STATUS_NORMAL} 保持一致。
 */
@Mapper
public interface AiTenderProjectMapper extends FrameBaseMapper<AiTenderProjectEntity> {

	/**
	 * 按租户与数据权限分页查询项目摘要。
	 * @param page 分页参数
	 * @param projectName 项目名称
	 * @param projectType 项目类型
	 * @param status 项目状态
	 * @param tenantId 租户 ID
	 * @param dataScope 数据权限
	 * @return 项目分页
	 */
	IPage<AiTenderProjectEntity> selectProjectPage(Page<AiTenderProjectEntity> page,
			@Param("projectName") String projectName, @Param("projectType") AiTenderProjectTypeEnum projectType,
			@Param("status") AiTenderProjectStatusEnum status, @Param("tenantId") Long tenantId,
			@Param("dataScope") DataScope dataScope);

	/**
	 * 查询数据权限范围内的项目详情。
	 * @param id 项目 ID
	 * @param tenantId 租户 ID
	 * @param dataScope 数据权限
	 * @return 项目详情
	 */
	AiTenderProjectEntity selectInScope(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("dataScope") DataScope dataScope);

	/**
	 * 锁定当前租户的项目记录。
	 * @param id 项目 ID
	 * @param tenantId 租户 ID
	 * @return 项目记录
	 */
	AiTenderProjectEntity selectCurrentInTenantForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

	/**
	 * 更新项目状态。
	 * @param id 项目 ID
	 * @param tenantId 租户 ID
	 * @param status 状态
	 * @param errorMessage 错误信息
	 * @param updateBy 修改人
	 * @return 影响行数
	 */
	int updateStatus(@Param("id") Long id, @Param("tenantId") Long tenantId,
			@Param("status") AiTenderProjectStatusEnum status, @Param("errorMessage") String errorMessage,
			@Param("updateBy") String updateBy);

	/**
	 * 保存项目工作流状态与版本。
	 * @param project 项目状态
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int saveWorkflowState(@Param("project") AiTenderProjectEntity project, @Param("tenantId") Long tenantId);

	/**
	 * 逻辑删除项目。
	 * @param id 项目 ID
	 * @param tenantId 租户 ID
	 * @return 影响行数
	 */
	int logicalDelete(@Param("id") Long id, @Param("tenantId") Long tenantId);

}
