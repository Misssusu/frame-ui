package com.shiwensoft.frame.app.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.app.api.entity.AppArticleEntity;

import java.util.List;

/**
 * 文章查询与排序服务，供管理端和 App 文章接口调用。
 */
public interface AppArticleService extends IService<AppArticleEntity> {

	/**
	 * 按传入 ID 顺序调整文章，保留未选中记录在排序序列中的位置。
	 * <p>
	 * 以当前租户内未删除记录的排序值、主键升序为基准，仅重排选中记录占据的位置， 再将全部记录的排序值从 1 起连续重编号。
	 * @param ids 按目标顺序排列的文章 ID；不可为 null 或空，不可包含 null、重复或不可用的 ID
	 * @throws IllegalArgumentException ID 列表为空、包含 null 或重复值，或指定记录已删除、不属于当前租户 或不存在
	 * @throws IllegalStateException 批量更新返回失败
	 */
	void sort(List<Long> ids);

	/**
	 * 获取文章并使阅读数+1
	 * @param id id
	 * @return
	 */
	AppArticleEntity getArticleAndIncrById(Long id, Long userId);

	/**
	 * 分页查询文章列表 包含分类名称
	 * @param page 分页参数
	 * @param appArticle 文章查询条件
	 * @return
	 */
	Page pageAndCname(Page page, AppArticleEntity appArticle);

}
