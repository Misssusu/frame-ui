package com.shiwensoft.frame.common.job.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.common.job.entity.JobLogEntity;
import org.apache.ibatis.annotations.Mapper;

/** 租户条件由 MyBatis-Plus 租户插件按当前上下文追加，服务条件由 JobLogStore 显式携带。 */
@Mapper
public interface JobLogMapper extends FrameBaseMapper<JobLogEntity> {

}
