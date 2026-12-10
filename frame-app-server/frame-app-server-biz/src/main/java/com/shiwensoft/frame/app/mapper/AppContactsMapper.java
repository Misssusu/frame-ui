package com.shiwensoft.frame.app.mapper;

import com.shiwensoft.frame.app.api.entity.AppContactsEntity;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 通讯录 Mapper。
 * <p>
 * 继承 {@link FrameBaseMapper} 后可配合数据权限插件执行范围查询。
 */
@Mapper
public interface AppContactsMapper extends FrameBaseMapper<AppContactsEntity> {


}
