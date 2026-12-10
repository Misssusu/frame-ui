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
package com.shiwensoft.frame.admin.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.entity.SysAuditLog;
import com.shiwensoft.frame.admin.mapper.SysAuditLogMapper;
import com.shiwensoft.frame.admin.service.SysAuditLogService;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.common.sensitive.util.DesensitizedUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * 审计记录表
 *
 * @author PIG
 * @date 2023-02-28 20:12:23
 */
@Service
public class SysAuditLogServiceImpl extends ServiceImpl<SysAuditLogMapper, SysAuditLog> implements SysAuditLogService {

	/**
	 * 分页查询审计日志（数据权限处理）
	 * @param page 分页条件
	 * @param sysAuditLog 查询条件
	 * @return page
	 */
	@Override
	public Page<SysAuditLog> getAuditsByScope(Page page, SysAuditLog sysAuditLog) {
		LambdaQueryWrapper<SysAuditLog> wrapper = Wrappers.lambdaQuery();
		wrapper.like(StrUtil.isNotBlank(sysAuditLog.getAuditName()), SysAuditLog::getAuditName,
				sysAuditLog.getAuditName());
		wrapper.like(StrUtil.isNotBlank(sysAuditLog.getAuditField()), SysAuditLog::getAuditField,
				sysAuditLog.getAuditField());
		wrapper.like(StrUtil.isNotBlank(sysAuditLog.getCreateBy()), SysAuditLog::getCreateBy,
				sysAuditLog.getCreateBy());

		// 数据权限限制，只查询本人的审计日志
		DataScope dataScope = new DataScope();
		dataScope.setUsername(SecurityUtils.getUser().getUsername());
		return desensitize(baseMapper.selectPageByScope(page, wrapper, dataScope));
	}

	/**
	 * 通过 id 查询脱敏后的审计日志。
	 * @param id 审计日志 id
	 * @return 脱敏后的审计日志
	 */
	@Override
	public SysAuditLog getDesensitizedById(Long id) {
		return desensitize(this.getById(id));
	}

	/**
	 * 查询脱敏后的审计日志列表。
	 * @param sysAuditLog 查询条件
	 * @param ids 指定 id 列表
	 * @return 脱敏后的审计日志列表
	 */
	@Override
	public List<SysAuditLog> listDesensitized(SysAuditLog sysAuditLog, Long[] ids) {
		LambdaQueryWrapper<SysAuditLog> wrapper = Wrappers.lambdaQuery(sysAuditLog);
		if (ArrayUtil.isNotEmpty(ids)) {
			wrapper.in(SysAuditLog::getId, CollUtil.toList(ids));
		}
		return desensitize(this.list(wrapper));
	}

	/**
	 * 对单条审计日志脱敏。根据审计字段名匹配脱敏策略，命中后对变更前后值（beforeVal/afterVal）就地脱敏；未命中则原样返回。
	 * @param auditLog 审计日志，可为 null
	 * @return 脱敏后的审计日志，入参为 null 时返回 null
	 */
	private SysAuditLog desensitize(SysAuditLog auditLog) {
		if (Objects.isNull(auditLog)) {
			return null;
		}
		UnaryOperator<String> desensitize = resolve(auditLog.getAuditField());
		if (Objects.isNull(desensitize)) {
			return auditLog;
		}
		auditLog.setBeforeVal(mask(auditLog.getBeforeVal(), desensitize));
		auditLog.setAfterVal(mask(auditLog.getAfterVal(), desensitize));
		return auditLog;
	}

	/**
	 * 对审计日志列表逐条脱敏。
	 * @param auditLogList 审计日志列表，可为 null
	 * @return 脱敏后的列表，入参为 null 时返回 null
	 */
	private List<SysAuditLog> desensitize(List<SysAuditLog> auditLogList) {
		if (Objects.isNull(auditLogList)) {
			return null;
		}
		auditLogList.forEach(this::desensitize);
		return auditLogList;
	}

	/**
	 * 对分页结果中的审计日志记录逐条脱敏。
	 * @param auditLogPage 审计日志分页结果，可为 null
	 * @return 脱敏后的分页结果，入参为 null 时返回 null
	 */
	private Page<SysAuditLog> desensitize(Page<SysAuditLog> auditLogPage) {
		if (Objects.isNull(auditLogPage)) {
			return null;
		}
		desensitize(auditLogPage.getRecords());
		return auditLogPage;
	}

	/**
	 * 对单个值应用脱敏函数。空白值直接返回，避免对无意义值脱敏。
	 * @param value 原始值
	 * @param desensitize 脱敏函数
	 * @return 脱敏后的值，空白时返回原值
	 */
	private String mask(String value, UnaryOperator<String> desensitize) {
		if (StrUtil.isBlank(value)) {
			return value;
		}
		return desensitize.apply(value);
	}

	/**
	 * 根据审计字段名匹配对应的脱敏策略。中文字段按业务语义包含匹配，英文密钥类字段按精确字段名匹配，未命中返回 null（不脱敏）。
	 * @param auditField 审计字段名
	 * @return 脱敏函数，无匹配时为 null
	 */
	private UnaryOperator<String> resolve(String auditField) {
		if (StrUtil.isBlank(auditField)) {
			return null;
		}
		String field = StrUtil.cleanBlank(auditField).toLowerCase(Locale.ROOT);
		if (StrUtil.containsAny(field, "手机号", "手机号码", "phone", "mobile")) {
			return DesensitizedUtils::mobilePhone;
		}
		if (StrUtil.containsAny(field, "电子邮箱", "邮箱", "email", "mail")) {
			return DesensitizedUtils::email;
		}
		if (StrUtil.containsAny(field, "密码", "password")) {
			return DesensitizedUtils::password;
		}
		if (StrUtil.containsAny(field, "身份证", "idcard")) {
			return DesensitizedUtils::idCardNum;
		}
		if (StrUtil.containsAny(field, "银行卡", "bankcard")) {
			return DesensitizedUtils::bankCard;
		}
		if (StrUtil.containsAny(field, "密钥", "令牌")
				|| StrUtil.equalsAny(field, "key", "secret", "token", "accesssecret", "appsecret")) {
			return DesensitizedUtils::key;
		}
		return null;
	}

}
