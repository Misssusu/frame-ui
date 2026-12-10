package com.shiwensoft.frame.app.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.shiwensoft.frame.app.api.entity.AppArticleCategoryEntity;
import com.shiwensoft.frame.app.api.entity.AppArticleCollectEntity;
import com.shiwensoft.frame.app.api.entity.AppArticleEntity;
import com.shiwensoft.frame.app.mapper.AppArticleCollectMapper;
import com.shiwensoft.frame.app.mapper.AppArticleMapper;
import com.shiwensoft.frame.app.service.AppArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.util.Objects;

/**
 * 文章资讯服务实现。
 * <p>
 * 负责文章列表关联分类名称、文章详情访问次数递增，以及当前用户收藏状态补充。
 *
 * @author pig
 * @date 2023-06-07 16:32:35
 */
@Service
@RequiredArgsConstructor
public class AppArticleServiceImpl extends ServiceImpl<AppArticleMapper, AppArticleEntity>
		implements AppArticleService {

	private final AppArticleCollectMapper collectMapper;

	/**
	 * 获取文章详情，并尝试将阅读数加 1。
	 * <p>
	 * 如果传入用户 ID，会额外查询该用户是否已收藏当前文章。 阅读数更新使用当前 visit 值作为条件，降低并发覆盖风险。
	 * @param id 文章 ID
	 * @param userId 当前用户 ID，可为空
	 * @return 文章详情
	 */
	@Override
	public AppArticleEntity getArticleAndIncrById(Long id, Long userId) {
		AppArticleEntity appArticleEntity = baseMapper.selectById(id);
		// 登录用户访问详情时，补充当前用户是否已收藏该文章。
		if (Objects.nonNull(userId)) {
			boolean exists = collectMapper.exists(Wrappers.<AppArticleCollectEntity>lambdaQuery()//
				.eq(AppArticleCollectEntity::getArticleId, appArticleEntity.getId())//
				.eq(AppArticleCollectEntity::getUserId, userId));
			appArticleEntity.setCollect(exists);
		}

		Integer nowVisit = appArticleEntity.getVisit();
		appArticleEntity.setVisit(nowVisit + 1);
		// 使用旧 visit 值作为更新条件，避免并发访问时直接覆盖最新阅读数。
		baseMapper.update(appArticleEntity,
				Wrappers.<AppArticleEntity>lambdaQuery()
					.eq(AppArticleEntity::getId, id)
					.eq(AppArticleEntity::getVisit, nowVisit));
		return appArticleEntity;
	}

	/**
	 * 分页查询文章列表，并关联分类名称。
	 * @param page 分页参数
	 * @param appArticle 文章查询条件
	 * @return 文章分页结果，包含分类名称 cname
	 */
	@Override
	public Page pageAndCname(Page page, AppArticleEntity appArticle) {
		MPJLambdaWrapper<AppArticleEntity> wrapper = new MPJLambdaWrapper<>();
		wrapper.selectAll(AppArticleEntity.class)
			.selectAs(AppArticleCategoryEntity::getName, AppArticleEntity.Fields.cname)
			.leftJoin(AppArticleCategoryEntity.class, AppArticleCategoryEntity::getId, AppArticleEntity::getCid)
			.like(StrUtil.isNotBlank(appArticle.getAuthor()), AppArticleEntity::getAuthor, appArticle.getAuthor())
			.like(StrUtil.isNotBlank(appArticle.getTitle()), AppArticleEntity::getTitle, appArticle.getTitle())
			.eq(Objects.nonNull(appArticle.getCid()), AppArticleEntity::getCid, appArticle.getCid())
			.orderByAsc(AppArticleEntity::getSort, AppArticleEntity::getId);
		return this.page(page, wrapper);
	}

	/**
	 * 按传入 ID 顺序调整文章，保留未选中记录在排序序列中的位置。
	 * <p>
	 * 以当前租户内未删除记录的排序值、主键升序为基准，仅重排选中记录占据的位置， 再将全部记录的排序值从 1 起连续重编号。
	 * @param ids 按目标顺序排列的文章 ID；不可为 null 或空，不可包含 null、重复或不可用的 ID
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
		List<AppArticleEntity> records = list(Wrappers.<AppArticleEntity>lambdaQuery()
			.orderByAsc(AppArticleEntity::getSort, AppArticleEntity::getId)
			.last("FOR UPDATE"));
		long matched = records.stream().filter(row -> selected.contains(row.getId())).count();
		Assert.isTrue(matched == ids.size(), "记录已变更，请刷新后重试");
		List<AppArticleEntity> updates = new ArrayList<>();
		int next = 0;
		for (int i = 0; i < records.size(); i++) {
			AppArticleEntity current = records.get(i);
			Long id = selected.contains(current.getId()) ? ids.get(next++) : current.getId();
			AppArticleEntity update = new AppArticleEntity();
			update.setId(id);
			update.setSort(i + 1);
			updates.add(update);
		}
		Assert.state(updateBatchById(updates), "排序保存失败");
	}

}
