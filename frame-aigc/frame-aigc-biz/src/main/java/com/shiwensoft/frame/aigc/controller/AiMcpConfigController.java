package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import com.shiwensoft.frame.aigc.service.AiMcpConfigService;
import com.shiwensoft.frame.aigc.vo.AiMcpConfigDesktopVO;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * MCP配置控制器 管理模型上下文协议(Model Context Protocol)的配置，用于AI模型的工具调用和集成
 *
 * @author frame
 * @date 2025-03-22 13:36:32
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiMcpConfig")
@Tag(description = "aiMcpConfig", name = "MCP配置表管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiMcpConfigController {

	private final AiMcpConfigService aiMcpConfigService;

	/**
	 * 分页查询MCP配置列表 支持按名称、类型、启用状态等条件筛选
	 * @param page 分页对象
	 * @param aiMcpConfig 查询条件
	 * @return 分页的MCP配置列表
	 */
	@Operation(summary = "分页查询", description = "分页查询")
	@GetMapping("/page")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R getAiMcpConfigPage(@ParameterObject Page page, @ParameterObject AiMcpConfigEntity aiMcpConfig) {
		LambdaQueryWrapper<AiMcpConfigEntity> wrapper = Wrappers.lambdaQuery();
		wrapper.like(StrUtil.isNotBlank(aiMcpConfig.getName()), AiMcpConfigEntity::getName, aiMcpConfig.getName());
		wrapper.eq(StrUtil.isNotBlank(aiMcpConfig.getMcpType()), AiMcpConfigEntity::getMcpType,
				aiMcpConfig.getMcpType());
		wrapper.eq(StrUtil.isNotBlank(aiMcpConfig.getMcpEnabled()), AiMcpConfigEntity::getMcpEnabled,
				aiMcpConfig.getMcpEnabled());
		return R.ok(aiMcpConfigService.page(page, wrapper));
	}

	/**
	 * 通过ID查询MCP配置详情 获取单个MCP配置的完整信息
	 * @param mcpId 配置ID
	 * @return MCP配置详情
	 */
	@Operation(summary = "通过id查询", description = "通过id查询")
	@GetMapping("/{mcpId}")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R getById(@PathVariable("mcpId") Long mcpId) {
		return R.ok(aiMcpConfigService.getById(mcpId));
	}

	/**
	 * 新增MCP配置 创建新的模型上下文协议配置
	 * @param aiMcpConfig MCP配置实体
	 * @return 操作结果
	 */
	@Operation(summary = "新增MCP配置表", description = "新增MCP配置表")
	@SysLog("新增MCP配置表")
	@PostMapping
	@HasPermission("knowledge_aiMcpConfig_add")
	public R save(@RequestBody AiMcpConfigEntity aiMcpConfig) {
		return R.ok(aiMcpConfigService.saveOrUpdateMcp(aiMcpConfig));
	}

	/**
	 * 修改MCP配置 更新现有的MCP配置信息
	 * @param aiMcpConfig MCP配置实体
	 * @return 操作结果
	 */
	@Operation(summary = "修改MCP配置表", description = "修改MCP配置表")
	@SysLog("修改MCP配置表")
	@PutMapping
	@HasPermission("knowledge_aiMcpConfig_edit")
	public R updateById(@RequestBody AiMcpConfigEntity aiMcpConfig) {
		return R.ok(aiMcpConfigService.saveOrUpdateMcp(aiMcpConfig));
	}

	/**
	 * 批量删除MCP配置 支持批量删除不再使用的MCP配置
	 * @param ids MCP配置ID数组
	 * @return 操作结果
	 */
	@Operation(summary = "通过id删除MCP配置表", description = "通过id删除MCP配置表")
	@SysLog("通过id删除MCP配置表")
	@DeleteMapping
	@HasPermission("knowledge_aiMcpConfig_del")
	public R removeById(@RequestBody Long[] ids) {
		return R.ok(aiMcpConfigService.removeBatchByIds(CollUtil.toList(ids)));
	}

	/**
	 * 导出MCP配置到Excel 将选中的MCP配置导出为Excel文件
	 * @param aiMcpConfig 查询条件
	 * @param ids 指定要导出的配置ID数组
	 * @return Excel文件流
	 */
	@ResponseExcel
	@GetMapping("/export")
	@HasPermission("knowledge_aiMcpConfig_export")
	public List<AiMcpConfigEntity> export(AiMcpConfigEntity aiMcpConfig, Long[] ids) {
		return aiMcpConfigService
			.list(Wrappers.lambdaQuery(aiMcpConfig).in(ArrayUtil.isNotEmpty(ids), AiMcpConfigEntity::getMcpId, ids));
	}

	/**
	 * 查询启用的MCP配置列表 获取所有启用状态的MCP配置
	 * @return 启用的MCP配置列表
	 */
	@Operation(summary = "查询列表", description = "查询列表")
	@GetMapping("/list")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R list() {
		return R.ok(aiMcpConfigService.list(Wrappers.<AiMcpConfigEntity>lambdaQuery()
			.eq(AiMcpConfigEntity::getMcpEnabled, YesNoEnum.YES.getCode())));
	}

	/**
	 * 查询 PigWork 桌面端可安装的当前 MCP 列表。
	 * @return 当前租户启用的 MCP 安装内容
	 */
	@Operation(summary = "查询 PigWork 可安装的 MCP 列表")
	@GetMapping("/desktop/list")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R<List<AiMcpConfigDesktopVO>> listForDesktop() {
		List<AiMcpConfigDesktopVO> list = aiMcpConfigService
			.list(Wrappers.<AiMcpConfigEntity>lambdaQuery()
				.eq(AiMcpConfigEntity::getMcpEnabled, YesNoEnum.YES.getCode()))
			.stream()
			.map(this::toDesktopVO)
			.toList();
		return R.ok(list);
	}

	/**
	 * 查询 PigWork 安装一个 MCP 所需的当前内容。
	 * @param mcpId MCP 配置主键
	 * @return 不包含环境变量或请求头秘密值的当前 MCP 配置
	 */
	@Operation(summary = "查询 PigWork MCP 安装内容")
	@GetMapping("/desktop/{mcpId}")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R<AiMcpConfigDesktopVO> getDesktopInstallContent(@PathVariable Long mcpId) {
		AiMcpConfigEntity config = aiMcpConfigService.getOne(Wrappers.<AiMcpConfigEntity>lambdaQuery()
			.eq(AiMcpConfigEntity::getMcpId, mcpId)
			.eq(AiMcpConfigEntity::getMcpEnabled, YesNoEnum.YES.getCode()));
		return config == null ? R.failed("MCP 不存在或未启用") : R.ok(toDesktopVO(config));
	}

	private AiMcpConfigDesktopVO toDesktopVO(AiMcpConfigEntity config) {
		return AiMcpConfigDesktopVO.builder()
			.mcpId(config.getMcpId())
			.name(config.getName())
			.description(config.getDescription())
			.mcpType(config.getMcpType())
			.command(config.getCommand())
			.sseUrl(config.getSseUrl())
			.parameters(config.getParameters())
			.environmentVariableNames(environmentVariableNames(config))
			.mcpEnabled(config.getMcpEnabled())
			.updateTime(config.getUpdateTime())
			.build();
	}

	private List<String> environmentVariableNames(AiMcpConfigEntity config) {
		if (StrUtil.isBlank(config.getEnvironmentVariables())) {
			return List.of();
		}
		String delimiter = "STDIO".equals(config.getMcpType()) ? "=" : ":";
		Set<String> names = new LinkedHashSet<>();
		for (String line : StrUtil.split(config.getEnvironmentVariables(), StrUtil.LF)) {
			if (!StrUtil.contains(line, delimiter)) {
				continue;
			}
			String name = StrUtil.subBefore(line, delimiter, false).trim();
			if (StrUtil.isNotBlank(name)) {
				names.add(name);
			}
		}
		return List.copyOf(names);
	}

	/**
	 * 查询MCP工具资源列表 获取指定MCP配置下可用的工具和资源
	 * @param aiMcpConfig MCP配置实体，用于指定查询哪个MCP
	 * @return 包含MCP工具资源列表的响应对象
	 */
	@Operation(summary = "查询MCP工具", description = "查询MCP功能列表")
	@GetMapping("/list/tools")
	@HasPermission("knowledge_aiMcpConfig_view")
	public R listTools(AiMcpConfigEntity aiMcpConfig) {

		try {
			return R.ok(aiMcpConfigService.listTools(aiMcpConfig));
		}
		catch (Exception e) {
			return R.failed("查询MCP工具资源列表失败: " + e.getMessage());
		}
	}

}
