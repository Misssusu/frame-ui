package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.aigc.entity.AiPromptHistoryEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI提示词版本历史 Mapper
 *
 * @author frame
 * @date 2025-12-13
 */
@Mapper
public interface AiPromptHistoryMapper extends BaseMapper<AiPromptHistoryEntity> {

}
