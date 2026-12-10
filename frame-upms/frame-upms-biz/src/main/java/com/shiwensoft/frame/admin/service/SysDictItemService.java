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

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.admin.api.dto.SysDictItemSortDTO;
import com.shiwensoft.frame.admin.api.entity.SysDictItem;
import com.shiwensoft.frame.common.core.util.R;

/**
 * 字典项
 *
 * @author frame
 * @date 2019/03/19
 */
public interface SysDictItemService extends IService<SysDictItem> {

	/**
	 * 删除字典项
	 * @param id 字典项ID
	 * @return
	 */
	R removeDictItem(Long id);

	/**
	 * 更新字典项
	 * @param item 字典项
	 * @return
	 */
	R updateDictItem(SysDictItem item);

    /**
     * 更新字典项排序
     *
     * @param sortDTO 字典项排序信息（包含字典 ID 和按目标顺序排列的字典项 ID 列表）
     * @return 成功 / 失败
     */
    R updateDictItemSort(SysDictItemSortDTO sortDTO);

}
