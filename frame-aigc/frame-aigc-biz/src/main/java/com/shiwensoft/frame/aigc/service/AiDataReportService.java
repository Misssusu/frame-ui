package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiDataReportCreateDTO;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.aigc.vo.AiDataReportVO;

/**
 * AI 问数数据报告服务。
 * <p>
 * 负责报告生命周期：创建并异步生成、主题切换、正文编辑、分享与导出。
 * </p>
 */
public interface AiDataReportService {

	/**
	 * 分页查询报告列表。
	 * @param page 分页参数
	 * @param dataId 数据集 ID，可空
	 * @param title 标题关键字，可空
	 * @return 报告分页
	 */
	IPage<AiDataReportVO> page(Page<AiDataReportEntity> page, Long dataId, String title);

	/**
	 * 创建报告并触发异步生成。
	 * @param dto 创建参数
	 * @return 新建报告
	 */
	AiDataReportVO create(AiDataReportCreateDTO dto);

	/**
	 * 切换报告主题。
	 * @param reportId 报告 ID
	 * @param themeCode 主题编码
	 * @return 更新后的报告
	 */
	AiDataReportVO changeTheme(Long reportId, String themeCode);

	/**
	 * 保存编辑后的正文 HTML。
	 * @param reportId 报告 ID
	 * @param bodyHtml 正文 HTML
	 * @return 更新后的报告
	 */
	AiDataReportVO saveBody(Long reportId, String bodyHtml);

	/**
	 * 开启或关闭匿名分享。
	 * @param reportId 报告 ID
	 * @param enabled 是否开启
	 * @return 更新后的报告
	 */
	AiDataReportVO changeShare(Long reportId, boolean enabled);

	/**
	 * 查询报告详情。
	 * @param reportId 报告 ID
	 * @return 报告展示对象
	 */
	AiDataReportVO get(Long reportId);

	/**
	 * 渲染完整预览 HTML。
	 * @param reportId 报告 ID
	 * @return 完整 HTML
	 */
	String preview(Long reportId);

	/**
	 * 获取可编辑正文 HTML。
	 * @param reportId 报告 ID
	 * @return 正文 HTML 片段
	 */
	String body(Long reportId);

	/**
	 * 按分享令牌渲染公开预览。
	 * @param token 分享令牌
	 * @return 完整 HTML
	 */
	String sharedPreview(String token);

	/**
	 * 导出完整 HTML 字节。
	 * @param reportId 报告 ID
	 * @return HTML 字节
	 */
	byte[] exportHtml(Long reportId);

	/**
	 * 删除报告。
	 * @param reportId 报告 ID
	 */
	void remove(Long reportId);
}
