package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI Skills 技能配置表数据访问层
 * <p>
 * 提供技能配置的数据库操作接口，继承 FrameBaseMapper 获得通用 CRUD 能力。
 * 支持按名称查重、状态筛选、分页查询等操作。
 *
 * @author frame
 * @date 2026-02-09
 */
@Mapper
public interface AiSkillsMapper extends FrameBaseMapper<AiSkillsEntity> {

}
