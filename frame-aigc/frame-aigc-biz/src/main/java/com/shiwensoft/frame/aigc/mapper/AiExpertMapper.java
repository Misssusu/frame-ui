package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiExpertEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 专家管理数据访问层。
 * <p>
 * 继承 {@link FrameBaseMapper} 提供通用 CRUD；JSON 字段依赖实体 {@code autoResultMap}。
 *
 * @author frame
 * @date 2026-09-11
 */
@Mapper
public interface AiExpertMapper extends FrameBaseMapper<AiExpertEntity> {

}
