/*
 *    Copyright (c) 2018-2025, frame All rights reserved.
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

package com.shiwensoft.frame.admin.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.admin.api.entity.SysAuditLog;

import java.util.List;

/**
 * 审计记录表
 *
 * @author PIG
 * @date 2023-02-28 20:12:23
 */
public interface SysAuditLogService extends IService<SysAuditLog> {

	/**
	 * 分页查询审计日志（数据权限处理）
	 * @param page 分页条件
	 * @param sysAuditLog 查询条件
	 * @return page
	 */
	Page<SysAuditLog> getAuditsByScope(Page page, SysAuditLog sysAuditLog);

	/**
	 * 通过 id 查询脱敏后的审计日志。
	 * @param id 审计日志 id
	 * @return 脱敏后的审计日志
	 */
	SysAuditLog getDesensitizedById(Long id);

	/**
	 * 查询脱敏后的审计日志列表。
	 * @param sysAuditLog 查询条件
	 * @param ids 指定 id 列表
	 * @return 脱敏后的审计日志列表
	 */
	List<SysAuditLog> listDesensitized(SysAuditLog sysAuditLog, Long[] ids);

}
