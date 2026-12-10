package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiDataReportCreateDTO;
import com.shiwensoft.frame.aigc.dto.AiDataReportHtmlDTO;
import com.shiwensoft.frame.aigc.dto.AiDataReportThemeDTO;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.aigc.service.AiDataReportService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * AI 问数数据报告接口
 * <p>
 * 基于已冻结的问数结果素材，生成、预览、编辑、导出和匿名分享数据分析报告。
 * 报告正文由异步任务编排，图表与表格只读取创建时冻结的快照，不回查聊天记录。
 * </p>
 *
 * @author frame
 * @date 2026-07-24
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiDataReport")
@Tag(description = "aiDataReport", name = "AI问数数据报告")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiDataReportController {

	private final AiDataReportService reportService;

	/**
	 * 分页查询数据报告列表
	 * @param page 分页参数
	 * @param dataId 可选，按 AI 问数数据集过滤
	 * @param title 可选，按报告标题模糊匹配
	 * @return 报告分页数据
	 */
	@GetMapping("/page")
	@HasPermission("knowledge_aiDataReport_view")
	@Operation(summary = "分页查询数据报告", description = "按数据集和标题筛选当前租户下的数据报告")
	public R page(@ParameterObject Page<AiDataReportEntity> page,
			@RequestParam(required = false) Long dataId,
			@RequestParam(required = false) String title) {
		return R.ok(reportService.page(page, dataId, title));
	}

	/**
	 * 查询数据报告详情
	 * @param reportId 报告 ID
	 * @return 报告展示对象
	 */
	@GetMapping("/{reportId}")
	@HasPermission("knowledge_aiDataReport_view")
	@Operation(summary = "查询数据报告详情", description = "返回报告元数据、生成状态与分享路径，不返回正文与素材快照")
	public R get(@PathVariable Long reportId) {
		return R.ok(reportService.get(reportId));
	}

	/**
	 * 创建数据报告
	 * <p>
	 * 创建后立即异步生成正文，前端可轮询列表/详情中的 generationStatus。
	 * </p>
	 * @param dto 创建参数，含数据集、生成模型引用、主题、补充要求与冻结素材
	 * @return 新建报告的展示对象
	 */
	@PostMapping
	@SysLog("创建AI问数数据报告")
	@HasPermission("knowledge_aiDataReport_add")
	@Operation(summary = "创建数据报告", description = "冻结所选问数结果，并按请求指定模型异步生成报告正文")
	public R create(@Valid @RequestBody AiDataReportCreateDTO dto) {
		return R.ok(reportService.create(dto));
	}

	/**
	 * 切换当前报告主题
	 * @param reportId 报告 ID
	 * @param dto 主题编码
	 * @return 更新后的报告展示对象
	 */
	@PutMapping("/{reportId}/theme")
	@HasPermission("knowledge_aiDataReport_edit")
	@Operation(summary = "切换当前报告主题", description = "仅切换外壳主题 CSS，不重新生成正文")
	public R changeTheme(@PathVariable Long reportId,
			@Valid @RequestBody AiDataReportThemeDTO dto) {
		return R.ok(reportService.changeTheme(reportId, dto.getThemeCode()));
	}

	/**
	 * 保存编辑后的报告正文 HTML
	 * @param reportId 报告 ID
	 * @param dto 正文 HTML
	 * @return 更新后的报告展示对象
	 */
	@PutMapping("/{reportId}/content")
	@SysLog("编辑AI问数数据报告")
	@HasPermission("knowledge_aiDataReport_edit")
	@Operation(summary = "保存编辑后的报告正文HTML", description = "清洗可执行标签后保存当前正文，图表引用仍受冻结快照约束")
	public R saveContent(@PathVariable Long reportId,
			@Valid @RequestBody AiDataReportHtmlDTO dto) {
		return R.ok(reportService.saveBody(reportId, dto.getBodyHtml()));
	}

	/**
	 * 开启或关闭匿名分享
	 * @param reportId 报告 ID
	 * @param enabled true 开启分享并生成令牌，false 关闭并清空令牌
	 * @return 更新后的报告展示对象
	 */
	@PutMapping("/{reportId}/share")
	@HasPermission("knowledge_aiDataReport_edit")
	@Operation(summary = "开启或关闭匿名分享", description = "开启后返回 sharePath，关闭后原链接立即失效")
	public R changeShare(@PathVariable Long reportId, @RequestParam boolean enabled) {
		return R.ok(reportService.changeShare(reportId, enabled));
	}

	/**
	 * 在线预览完整报告 HTML
	 * @param reportId 报告 ID
	 * @return 完整 HTML 页面
	 */
	@GetMapping("/{reportId}/preview")
	@HasPermission("knowledge_aiDataReport_view")
	@Operation(summary = "在线预览当前报告", description = "返回含主题外壳与图表初始化脚本的完整 HTML")
	public ResponseEntity<String> preview(@PathVariable Long reportId) {
		return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(reportService.preview(reportId));
	}

	/**
	 * 获取报告正文 HTML 片段
	 * @param reportId 报告 ID
	 * @return 仅正文 HTML，供编辑器加载
	 */
	@GetMapping("/{reportId}/body")
	@HasPermission("knowledge_aiDataReport_view")
	@Operation(summary = "获取报告正文HTML", description = "返回可编辑的正文片段，不含后台外壳模板")
	public ResponseEntity<String> body(@PathVariable Long reportId) {
		return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(reportService.body(reportId));
	}

	/**
	 * 导出自包含 HTML 文件
	 * @param reportId 报告 ID
	 * @return 附件形式的 HTML 字节流
	 */
	@GetMapping("/{reportId}/export/html")
	@HasPermission("knowledge_aiDataReport_view")
	@Operation(summary = "导出自包含HTML", description = "导出可离线打开的完整报告 HTML")
	public ResponseEntity<byte[]> exportHtml(@PathVariable Long reportId) {
		return attachment(reportService.exportHtml(reportId), "ai-data-report.html", MediaType.TEXT_HTML);
	}

	/**
	 * 删除数据报告
	 * @param reportId 报告 ID
	 * @return 操作结果
	 */
	@DeleteMapping("/{reportId}")
	@SysLog("删除AI问数数据报告")
	@HasPermission("knowledge_aiDataReport_del")
	@Operation(summary = "删除数据报告", description = "逻辑删除指定报告")
	public R remove(@PathVariable Long reportId) {
		reportService.remove(reportId);
		return R.ok();
	}

	/**
	 * 匿名查看已分享报告
	 * <p>
	 * 无需登录，仅当分享开关开启且令牌有效时可读。
	 * </p>
	 * @param token 分享令牌
	 * @return 完整 HTML 页面
	 */
	@GetMapping("/share/html/{token}")
	@Inner(value = false)
	@Operation(summary = "匿名查看当前分享报告", description = "公开接口，按分享令牌渲染报告")
	public ResponseEntity<String> sharedPreview(@PathVariable String token) {
		return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(reportService.sharedPreview(token));
	}

	/**
	 * 构造下载附件响应
	 * @param content 文件内容
	 * @param filename 下载文件名
	 * @param contentType 内容类型
	 * @return HTTP 响应
	 */
	private ResponseEntity<byte[]> attachment(byte[] content, String filename, MediaType contentType) {
		return ResponseEntity.ok()
			.contentType(contentType)
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
				.filename(filename, StandardCharsets.UTF_8).build().toString())
			.body(content);
	}
}
