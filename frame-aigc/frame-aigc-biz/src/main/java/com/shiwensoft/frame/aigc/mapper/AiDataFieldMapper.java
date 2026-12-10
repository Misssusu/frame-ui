package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.aigc.entity.AiDataFieldEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI字段管理数据访问接口
 * <p>
 * 提供AI字段管理表的数据库访问操作 用于管理数据表字段的元数据信息，支持字段注释的虚拟化和修正
 *
 * @author pig
 * @date 2025-03-26
 */
@Mapper
public interface AiDataFieldMapper extends FrameBaseMapper<AiDataFieldEntity> {

}