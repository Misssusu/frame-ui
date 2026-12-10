package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文档可见角色关系数据访问接口。
 *
 * @author frame
 * @date 2026-08-10
 */
@Mapper
public interface AiDocumentRoleMapper extends BaseMapper<AiDocumentRoleEntity> {

	/**
	 * 查询知识库内所有有效文档及其角色关系。未限定角色的文档返回一行且 roleId 为空。
	 * @param datasetId 知识库ID
	 * @return 文档角色关系行
	 */
	List<AiDocumentRoleEntity> selectDocumentRoleRows(@Param("datasetId") Long datasetId);

}
