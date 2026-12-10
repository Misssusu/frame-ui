package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI文档切片Mapper接口
 * <p>
 * 该接口提供了对AI文档切片数据表的数据访问操作。 继承自FrameBaseMapper，自动拥有基本的CRUD操作功能。
 * </p>
 *
 * @author frame code generator
 * @since 2023-01-01
 */
@Mapper
public interface AiSliceMapper extends FrameBaseMapper<AiSliceEntity> {

}