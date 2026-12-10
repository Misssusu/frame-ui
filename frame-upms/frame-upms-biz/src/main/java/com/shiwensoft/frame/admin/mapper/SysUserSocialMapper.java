/*
 *    Copyright (c) 2018-2026, frame All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 * Neither the name of the pig4cloud.com developer nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 * Author: frame
 */

package com.shiwensoft.frame.admin.mapper;

import com.shiwensoft.frame.admin.api.entity.SysUserSocial;
import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户社交登录身份 Mapper
 *
 * @author frame
 * @date 2026-08-04
 */
@Mapper
public interface SysUserSocialMapper extends FrameBaseMapper<SysUserSocial> {

	/**
	 * 根据用户ID查询已绑定的社交平台类型
	 *
	 * @param userId 用户ID
	 * @return 已绑定的社交平台类型列表
	 */
	List<String> selectTypesByUserId(@Param("userId") Long userId);

}
