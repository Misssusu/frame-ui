package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI模型Mapper接口
 * <p>
 * 该接口提供了对AI模型数据表的数据访问操作。 继承自FrameBaseMapper，自动拥有基本的CRUD操作功能。
 * </p>
 *
 */
@Mapper
public interface AiModelMapper extends FrameBaseMapper<AiModelEntity> {

}