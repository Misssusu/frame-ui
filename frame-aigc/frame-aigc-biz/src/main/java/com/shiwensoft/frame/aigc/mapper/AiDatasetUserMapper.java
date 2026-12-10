package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.aigc.constant.AiResourceTypeEnum;
import com.shiwensoft.frame.aigc.entity.AiDatasetUserEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 知识库用户权限数据访问接口
 * <p>
 * 提供知识库与流程可见用户关系表的数据库访问操作，用于管理资源访问权限。
 *
 * @author frame
 * @date 2026-04-24
 */
@Mapper
public interface AiDatasetUserMapper extends BaseMapper<AiDatasetUserEntity> {

	/**
	 * 查询指定用户可见的去重资源ID列表。
	 *
	 * @param resourceType 资源类型，用于区分知识库或流程
	 * @param userId 用户ID，为空时查询所有设置了可见范围的资源
	 * @return 去重后的资源ID列表，无匹配数据时返回空列表
	 */
	List<Long> selectDistinctDatasetId(@Param("resourceType") AiResourceTypeEnum resourceType,
			@Param("userId") Long userId);

}
