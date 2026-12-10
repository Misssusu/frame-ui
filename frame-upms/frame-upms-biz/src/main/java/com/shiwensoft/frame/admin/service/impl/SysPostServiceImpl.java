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

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.constant.UpmsErrorCodes;
import com.shiwensoft.frame.admin.api.entity.SysPost;
import com.shiwensoft.frame.admin.api.vo.PostExcelVO;
import com.shiwensoft.frame.admin.mapper.SysPostMapper;
import com.shiwensoft.frame.admin.service.SysPostService;
import com.shiwensoft.frame.common.core.util.MsgUtils;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.vo.ErrorMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.validation.BindingResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 岗位信息表
 *
 * @author fxz
 * @date 2022-03-26 12:50:43
 */
@Service
public class SysPostServiceImpl extends ServiceImpl<SysPostMapper, SysPost> implements SysPostService {

	/**
	 * 导入岗位
	 * @param excelVOList 岗位列表
	 * @param bindingResult 通用校验结果，其 target 持有错误信息列表
	 * @return 全部导入成功返回 ok；存在校验失败时返回携带错误信息列表的 failed
	 */
	@Override
	public R importPost(List<PostExcelVO> excelVOList, BindingResult bindingResult) {
		// 通用校验获取失败的数据
		List<ErrorMessage> errorMessageList = (List<ErrorMessage>) bindingResult.getTarget();

		// 个性化校验逻辑
		List<SysPost> postList = this.list();

		// 执行数据插入操作 组装 PostDto
		for (PostExcelVO excel : excelVOList) {
			Set<String> errorMsg = new HashSet<>();
			// 检验岗位名称或者岗位编码是否存在
			boolean existPost = postList.stream()
				.anyMatch(post -> excel.getPostName().equals(post.getPostName())
						|| excel.getPostCode().equals(post.getPostCode()));

			if (existPost) {
				errorMsg.add(MsgUtils.getMessage(UpmsErrorCodes.SYS_POST_NAMEORCODE_EXISTING, excel.getPostName(),
						excel.getPostCode()));
			}

			// 数据合法情况
			if (CollUtil.isEmpty(errorMsg)) {
				insertExcelPost(excel);
			}
			else {
				// 数据不合法
				errorMessageList.add(new ErrorMessage(excel.getLineNum(), errorMsg));
			}
		}
		if (CollUtil.isNotEmpty(errorMessageList)) {
			return R.failed(errorMessageList);
		}
		return R.ok();
	}

	/**
	 * 导出excel 表格
	 * @return
	 */
	@Override
	public List<PostExcelVO> listPost(SysPost query, Long[] ids) {
		List<SysPost> postList = this
			.list(Wrappers.lambdaQuery(query).in(ArrayUtil.isNotEmpty(ids), SysPost::getPostId, CollUtil.toList(ids)));
		// 转换成execl 对象输出
		return postList.stream().map(post -> {
			PostExcelVO postExcelVO = new PostExcelVO();
			BeanUtil.copyProperties(post, postExcelVO);
			return postExcelVO;
		}).toList();
	}

	/**
	 * 插入excel Post
	 */
	private void insertExcelPost(PostExcelVO excel) {
		SysPost sysPost = new SysPost();
		BeanUtil.copyProperties(excel, sysPost);
		this.save(sysPost);
	}

	/**
	 * 按传入 ID 顺序调整岗位，保留未选中记录在排序序列中的位置。
	 * <p>
	 * 以当前租户内未删除记录的排序值、主键升序为基准，仅重排选中记录占据的位置， 再将全部记录的排序值从 1 起连续重编号。
	 * @param ids 按目标顺序排列的岗位 ID；不可为 null 或空，不可包含 null、重复或不可用的 ID
	 * @throws IllegalArgumentException ID 列表为空、包含 null 或重复值，或指定记录已删除、不属于当前租户 或不存在
	 * @throws IllegalStateException 批量更新返回失败
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public void sort(List<Long> ids) {
		Assert.notEmpty(ids, "排序记录不能为空");
		Set<Long> selected = new HashSet<>(ids);
		Assert.isTrue(!selected.contains(null) && selected.size() == ids.size(), "排序记录无效");
		// 锁定统一顺序，避免重复排序值和分页边界导致拖动后顺序丢失。
		List<SysPost> records = list(Wrappers.<SysPost>lambdaQuery()
			.orderByAsc(SysPost::getPostSort, SysPost::getPostId)
			.last("FOR UPDATE"));
		long matched = records.stream().filter(row -> selected.contains(row.getPostId())).count();
		Assert.isTrue(matched == ids.size(), "记录已变更，请刷新后重试");
		List<SysPost> updates = new ArrayList<>();
		int next = 0;
		for (int i = 0; i < records.size(); i++) {
			SysPost current = records.get(i);
			Long id = selected.contains(current.getPostId()) ? ids.get(next++) : current.getPostId();
			SysPost update = new SysPost();
			update.setPostId(id);
			update.setPostSort(i + 1);
			updates.add(update);
		}
		Assert.state(updateBatchById(updates), "排序保存失败");
	}

}
