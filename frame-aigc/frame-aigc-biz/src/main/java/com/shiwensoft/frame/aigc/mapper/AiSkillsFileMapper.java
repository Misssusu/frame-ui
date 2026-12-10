package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI Skills 支持文件表数据访问层
 * <p>
 * 提供技能支持文件的数据库操作接口，继承 FrameBaseMapper 获得通用 CRUD 能力。
 * 支持按 skillId 查询关联文件、批量插入和级联删除等操作。
 *
 * @author frame
 * @date 2026-02-09
 */
@Mapper
public interface AiSkillsFileMapper extends FrameBaseMapper<AiSkillsFileEntity> {

}
