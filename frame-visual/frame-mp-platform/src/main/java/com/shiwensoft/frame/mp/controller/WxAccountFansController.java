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
package com.shiwensoft.frame.mp.controller;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import cn.hutool.core.util.ArrayUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.sensitive.util.DesensitizedUtils;
import com.shiwensoft.frame.mp.entity.vo.WxAccountFansExcelVO;
import java.util.List;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.mp.entity.WxAccountFans;
import com.shiwensoft.frame.mp.service.WxAccountFansService;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 微信公众号粉丝管理，委托服务层维护粉丝及微信状态，并提供按列表条件筛选的脱敏 Excel 导出。
 *
 * @author frame
 * @date 2019-03-26 22:08:08
 */
@RestController
@AllArgsConstructor
@RequestMapping("/wx-account-fans")
@Tag(name = "公众号粉丝管理")
public class WxAccountFansController {

	private final WxAccountFansService wxAccountFansService;

	/**
	 * 导出当前租户内符合筛选条件的全部粉丝，不受分页参数限制。 OpenID 始终按密钥规则脱敏，仅转换导出副本，不修改数据库实体。
	 * @param query 查询条件；公众号 AppID 为空时不限定公众号，昵称为空时不限定昵称
	 * @return Excel 行数据；无匹配记录时返回空列表，由 ResponseExcel 输出表头
	 */
	@Operation(summary = "导出公众号粉丝", description = "按公众号和昵称筛选全部记录，OpenID 脱敏导出")
	@ResponseExcel(name = "fans")
	@GetMapping("/export")
	@HasPermission("mp_wxaccountfans_sync")
	public List<WxAccountFansExcelVO> export(WxAccountFans query) {
		return wxAccountFansService
			.list(Wrappers.<WxAccountFans>lambdaQuery()
				.eq(StrUtil.isNotBlank(query.getWxAccountAppid()), WxAccountFans::getWxAccountAppid,
						query.getWxAccountAppid())
				.like(StrUtil.isNotBlank(query.getNickname()), WxAccountFans::getNickname, query.getNickname()))
			.stream()
			.map(fan -> {
				WxAccountFansExcelVO row = new WxAccountFansExcelVO();
				BeanUtil.copyProperties(fan, row, "openid", "subscribeStatus", "subscribeTime", "isBlack", "tagIds");
				// Excel 不经过 Jackson 的 @Sensitive 序列化，单独对导出副本脱敏。
				row.setOpenid(DesensitizedUtils.key(fan.getOpenid()));
				row.setSubscribeStatus(YesNoEnum.YES.getCode().equals(fan.getSubscribeStatus()) ? "已关注" : "未关注");
				row.setSubscribeTime(fan.getSubscribeTime() == null ? StrUtil.EMPTY
						: LocalDateTimeUtil.format(fan.getSubscribeTime(), DatePattern.NORM_DATETIME_PATTERN));
				row.setIsBlack(CommonConstants.FAIL.equals(fan.getIsBlack()) ? YesNoEnum.YES.getDesc()
						: YesNoEnum.NO.getDesc());
				row.setTagIds(ArrayUtil.join(fan.getTagIds(), StrUtil.COMMA));
				return row;
			})
			.toList();
	}

	/**
	 * 分页查询
	 * @param page 分页对象
	 * @param wxAccountFans 微信公众号粉丝
	 * @return
	 */
	@GetMapping("/page")
	public R getWxAccountFansPage(Page page, WxAccountFans wxAccountFans) {
		return R.ok(wxAccountFansService.getFansWithTagPage(page, wxAccountFans));
	}

	/**
	 * 通过id查询微信公众号粉丝
	 * @param id id
	 * @return R
	 */
	@GetMapping("/{id}")
	public R getById(@PathVariable("id") Long id) {
		return R.ok(wxAccountFansService.getById(id));
	}

	/**
	 * 修改粉丝备注及标签，通过 ID 恢复数据库中的真实 OpenID 和公众号 AppID 后调用微信。
	 * @param wxAccountFans 待更新数据，须包含粉丝 ID；回显 OpenID 可为脱敏值
	 * @return 更新成功返回成功响应；记录不存在返回失败响应，客户端应保留编辑状态并提示刷新
	 * @throws Exception 数据库或微信调用异常，交由统一异常处理器转换为失败响应
	 */
	@Operation(summary = "修改公众号粉丝")
	@SysLog("修改微信公众号粉丝")
	@PutMapping
	@HasPermission("mp_wxaccountfans_edit")
	public R updateById(@RequestBody WxAccountFans wxAccountFans) {
		if (!Boolean.TRUE.equals(wxAccountFansService.updateFans(wxAccountFans))) {
			return R.failed("粉丝记录不存在，请刷新后重试");
		}
		return R.ok(Boolean.TRUE);
	}

	/**
	 * 通过id删除微信公众号粉丝
	 * @param id id
	 * @return R
	 */
	@SysLog("删除微信公众号粉丝")
	@DeleteMapping("/{id}")
	@HasPermission("mp_wxaccountfans_del")
	public R removeById(@PathVariable Long id) {
		return R.ok(wxAccountFansService.removeById(id));
	}

	/**
	 * 同步粉丝
	 * @param appId
	 * @return
	 */
	@PostMapping("/sync/{appId}")
	@HasPermission("mp_wxaccountfans_sync")
	public R sync(@PathVariable String appId) {
		wxAccountFansService.syncAccountFans(appId);
		return R.ok();
	}

	/**
	 * 取消拉黑
	 * @param ids
	 * @param appId
	 * @return
	 */
	@PostMapping("/unblack/{appId}")
	public R unblack(@RequestBody Long[] ids, @PathVariable String appId) {
		return R.ok(wxAccountFansService.unblack(ids, appId));
	}

	@PostMapping("/black/{appId}")
	public R black(@RequestBody Long[] ids, @PathVariable String appId) {
		return R.ok(wxAccountFansService.black(ids, appId));
	}

}
