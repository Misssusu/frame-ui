package com.shiwensoft.frame.flow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.flow.entity.FlowNotice;
import org.apache.ibatis.annotations.Mapper;

/** 流程通知事件表 flow_notice 数据访问。 */
@Mapper
public interface FlowNoticeMapper extends BaseMapper<FlowNotice> {

}
