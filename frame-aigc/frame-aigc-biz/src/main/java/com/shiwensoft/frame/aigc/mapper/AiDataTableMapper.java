package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.aigc.entity.AiDataTableEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI数据表管理数据访问接口
 * <p>
 * 提供AI数据表管理表的数据库访问操作 用于管理数据库表的元数据信息，支持表注释的虚拟化管理
 *
 * @author pig
 */
@Mapper
public interface AiDataTableMapper extends FrameBaseMapper<AiDataTableEntity> {

}