package com.shiwensoft.frame.app.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.app.api.entity.AppArticleCategoryEntity;
import com.shiwensoft.frame.app.mapper.AppArticleCategoryMapper;
import com.shiwensoft.frame.app.service.AppArticleCategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 文章分类表
 *
 * @author pig
 * @date 2023-06-07 16:28:03
 */
@Service
public class AppArticleCategoryServiceImpl extends ServiceImpl<AppArticleCategoryMapper, AppArticleCategoryEntity>
		implements AppArticleCategoryService {

	/**
	 * 按传入 ID 顺序调整文章分类，保留未选中记录在排序序列中的位置。
	 * <p>
	 * 以当前租户内未删除记录的排序值、主键升序为基准，仅重排选中记录占据的位置， 再将全部记录的排序值从 1 起连续重编号。
	 * @param ids 按目标顺序排列的文章分类 ID；不可为 null 或空，不可包含 null、重复或不可用的 ID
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
		List<AppArticleCategoryEntity> records = list(Wrappers.<AppArticleCategoryEntity>lambdaQuery()
			.orderByAsc(AppArticleCategoryEntity::getSort, AppArticleCategoryEntity::getId)
			.last("FOR UPDATE"));
		long matched = records.stream().filter(row -> selected.contains(row.getId())).count();
		Assert.isTrue(matched == ids.size(), "记录已变更，请刷新后重试");
		List<AppArticleCategoryEntity> updates = new ArrayList<>();
		int next = 0;
		for (int i = 0; i < records.size(); i++) {
			AppArticleCategoryEntity current = records.get(i);
			Long id = selected.contains(current.getId()) ? ids.get(next++) : current.getId();
			AppArticleCategoryEntity update = new AppArticleCategoryEntity();
			update.setId(id);
			update.setSort(i + 1);
			updates.add(update);
		}
		Assert.state(updateBatchById(updates), "排序保存失败");
	}

}
