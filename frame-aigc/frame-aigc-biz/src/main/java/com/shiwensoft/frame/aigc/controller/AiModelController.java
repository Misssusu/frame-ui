package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiModelCatalogDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderCheckDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderSortDTO;
import com.shiwensoft.frame.aigc.dto.AiModelRuntimeCatalogDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyAccessValidator;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * AI模型配置控制器 管理AI模型的配置信息，包括模型参数、默认模型设置、模型同步等功能
 *
 * @author frame
 * @date 2024-09-27 23:37:54
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiModel")
@Tag(description = "aiModel", name = "模型配置管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiModelController {

	private final AiModelService aiModelService;

	private final OpenAIProxyAccessValidator openAIProxyAccessValidator;

	/**
	 * 分页查询模型配置列表 支持按模型类型筛选
	 * @param page 分页对象
	 * @param aiModel 查询条件
	 * @return 分页的模型配置列表
	 */
	@Operation(summary = "分页查询", description = "分页查询")
	@GetMapping("/page")
	@HasPermission("knowledge_aiModel_view")
	public R getAiModelPage(@ParameterObject Page<AiModelEntity> page, @ParameterObject AiModelEntity aiModel) {
		Page<AiModelEntity> modelPage = aiModelService.page(page, Wrappers.<AiModelEntity>lambdaQuery()
			.ne(AiModelEntity::getModelType, "Agent")
			.eq(StrUtil.isNotBlank(aiModel.getModelType()), AiModelEntity::getModelType, aiModel.getModelType()));
		modelPage.setRecords(aiModelService.maskModelsForView(modelPage.getRecords()));
		return R.ok(modelPage);
	}

	/**
	 * 查询AI模型详情列表 获取模型详细信息，默认模型优先显示
	 * @param aiModel 查询条件
	 * @return 模型详情列表
	 */
	@Inner(value = false)
	@Operation(summary = "列表查询", description = "列表查询")
	@GetMapping("/details")
	public R getDetails(@ParameterObject AiModelEntity aiModel) {
		// 如果是默认模型，则优先显示
		return R.ok(aiModelService.maskModelsForView(
				aiModelService.list(Wrappers.lambdaQuery(aiModel).ne(AiModelEntity::getModelType, "Agent").orderByDesc(AiModelEntity::getDefaultModel))));
	}

	/**
	 * 按类型查询模型列表 支持按多个模型类型查询，默认模型和最新创建的优先排序
	 * @param modelType 模型类型数组
	 * @return 模型列表
	 */
	@Operation(summary = "列表查询", description = "列表查询")
	@GetMapping("/list")
	public R list(String[] modelType) {
		return R.ok(aiModelService.listEnabledModels(modelType));
	}

	/**
	 * 获取 PigWork 桌面端运行时模型目录。
	 * <p>
	 * 已登录租户用户即可访问，无需模型管理权限。响应不包含模型凭据和真实服务地址，禁止缓存。
	 * @param response HTTP响应，用于写入 Cache-Control: no-store
	 * @return 企业模型运行时目录
	 */
	@Operation(summary = "获取桌面端运行时模型目录", description = "获取当前租户可供 PigWork 选择的模型目录")
	@GetMapping("/runtime/catalog")
	@NoEncrypt
	public R<AiModelRuntimeCatalogDTO> runtimeCatalog(HttpServletResponse response) {
		openAIProxyAccessValidator.requireTenantUser();
		response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
		return R.ok(aiModelService.getRuntimeCatalog());
	}

	/**
	 * 查询厂商列表
	 * @return 厂商列表
	 */
	@Operation(summary = "查询厂商列表", description = "查询厂商列表")
	@GetMapping("/providers")
	@HasPermission("knowledge_aiModel_view")
	public R providers() {
		return aiModelService.listProviders();
	}

	/**
	 * 查询厂商详情
	 * @param id 厂商记录ID
	 * @return 厂商详情
	 */
	@Operation(summary = "查询厂商详情", description = "查询厂商详情")
	@GetMapping("/providers/{id}")
	@HasPermission("knowledge_aiModel_view")
	public R provider(@PathVariable Long id) {
		return aiModelService.getProvider(id);
	}

	/**
	 * 删除自定义厂商
	 * @param id 厂商记录ID
	 * @return 操作结果
	 */
	@Operation(summary = "删除自定义厂商", description = "内置厂商及仍有模型配置的厂商不可删除")
	@SysLog("删除自定义厂商")
	@DeleteMapping("/providers/{id}")
	@HasPermission("knowledge_aiModel_del")
	public R removeProvider(@PathVariable Long id) {
		return aiModelService.removeProvider(id);
	}

	/**
	 * 新增厂商配置
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	@Operation(summary = "新增厂商配置", description = "新增厂商配置")
	@SysLog("新增厂商配置")
	@PostMapping("/providers")
	@HasPermission("knowledge_aiModel_add")
	public R saveProvider(@Valid @RequestBody AiModelProviderDTO providerDTO) {
		return aiModelService.saveProvider(providerDTO);
	}

	/**
	 * 修改厂商配置
	 * @param id 厂商记录ID
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	@Operation(summary = "修改厂商配置", description = "修改厂商配置")
	@SysLog("修改厂商配置")
	@PutMapping("/providers/{id}")
	@HasPermission("knowledge_aiModel_edit")
	public R updateProvider(@PathVariable Long id, @Valid @RequestBody AiModelProviderDTO providerDTO) {
		return aiModelService.updateProvider(id, providerDTO);
	}

	/**
	 * 更新厂商排序
	 * @param sortDTO 厂商排序信息
	 * @return 操作结果
	 */
	@Operation(summary = "更新厂商排序", description = "更新厂商排序")
	@SysLog("更新厂商排序")
	@PutMapping("/providers/sort")
	@HasPermission("knowledge_aiModel_edit")
	public R sortProviders(@Valid @RequestBody AiModelProviderSortDTO sortDTO) {
		return aiModelService.sortProviders(sortDTO);
	}

	/**
	 * 检测厂商配置
	 * @param id 厂商记录ID
	 * @param checkDTO 检测参数
	 * @return 操作结果
	 */
	@Operation(summary = "检测厂商配置", description = "检测厂商配置")
	@SysLog("检测厂商配置")
	@PostMapping("/providers/{id}/check")
	@HasPermission("knowledge_aiModel_edit")
	public R checkProvider(@PathVariable Long id, @RequestBody AiModelProviderCheckDTO checkDTO) {
		return aiModelService.checkProvider(id, checkDTO);
	}

	/**
	 * 查询厂商模型覆盖列表
	 * @param providerId 厂商记录ID
	 * @return 模型覆盖列表
	 */
	@Operation(summary = "查询厂商模型列表", description = "查询厂商模型列表")
	@GetMapping("/providers/{providerId}/models")
	@HasPermission("knowledge_aiModel_view")
	public R providerModels(@PathVariable Long providerId) {
		return aiModelService.listProviderModels(providerId);
	}

	/**
	 * 新增厂商模型覆盖
	 * @param providerId 厂商记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	@Operation(summary = "新增厂商模型配置", description = "新增厂商模型配置")
	@SysLog("新增厂商模型配置")
	@PostMapping("/providers/{providerId}/models")
	@HasPermission("knowledge_aiModel_add")
	public R saveProviderModel(@PathVariable Long providerId, @RequestBody AiModelCatalogDTO catalogDTO) {
		return aiModelService.saveProviderModel(providerId, catalogDTO);
	}

	/**
	 * 修改厂商模型覆盖
	 * @param id 模型记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	@Operation(summary = "修改厂商模型配置", description = "修改厂商模型配置")
	@SysLog("修改厂商模型配置")
	@PutMapping("/models/{id}")
	@HasPermission("knowledge_aiModel_edit")
	public R updateProviderModel(@PathVariable Long id, @RequestBody AiModelCatalogDTO catalogDTO) {
		return aiModelService.updateProviderModel(id, catalogDTO);
	}

	/**
	 * 校验平台别名是否已被占用，跨租户判断，只返回是否存在，不暴露其他租户的模型数据
	 * @param name 平台别名
	 * @param id 编辑时传当前模型ID，新增时为空
	 * @return 已被占用返回 true
	 */
	@Operation(summary = "校验平台别名", description = "校验平台别名")
	@GetMapping("/check-name")
	@HasPermission("knowledge_aiModel_view")
	public R<Boolean> checkName(@RequestParam String name, @RequestParam(required = false) Long id) {
		return R.ok(aiModelService.existsName(StrUtil.trim(name), id));
	}

	/**
	 * 通过ID查询模型配置详情 获取单个模型的完整配置信息
	 * @param id 模型ID
	 * @return 模型配置详情
	 */
	@Operation(summary = "通过id查询", description = "通过id查询")
	@GetMapping("/{id}")
	@HasPermission("knowledge_aiModel_view")
	public R getById(@PathVariable("id") Long id) {
		return R.ok(aiModelService.maskModelForView(aiModelService.getById(id)));
	}

	/**
	 * 新增AI模型配置 添加新的AI模型配置，包括模型参数和连接信息
	 * @param aiModel 模型配置实体
	 * @return 操作结果
	 */
	@Operation(summary = "新增模型配置", description = "新增模型配置")
	@SysLog("新增模型配置")
	@PostMapping
	@HasPermission("knowledge_aiModel_add")
	public R save(@RequestBody AiModelEntity aiModel) {
		return aiModelService.saveModel(aiModel);
	}

	/**
	 * 同步模型配置 刷新模型配置，确保更换模型后立即生效
	 * @return 同步结果
	 */
	@Operation(summary = "同步模型", description = "同步模型，避免换成模型后，模型不生效")
	@SysLog("同步模型")
	@PostMapping("/sync")
	@HasPermission("knowledge_aiModel_add")
	public R sync() {
		return aiModelService.syncModel();
	}

	/**
	 * 修改AI模型配置 更新现有模型的配置信息
	 * @param aiModel 模型配置实体
	 * @return 操作结果
	 */
	@Operation(summary = "修改模型配置", description = "修改模型配置")
	@SysLog("修改模型配置")
	@PutMapping
	@HasPermission("knowledge_aiModel_edit")
	public R updateById(@RequestBody AiModelEntity aiModel) {
		return aiModelService.updateModel(aiModel);
	}

	/**
	 * 批量删除模型配置 支持批量删除不再使用的模型配置
	 * @param ids 模型ID数组
	 * @return 操作结果
	 */
	@Operation(summary = "通过id删除模型配置", description = "通过id删除模型配置")
	@SysLog("通过id删除模型配置")
	@DeleteMapping
	@HasPermission("knowledge_aiModel_del")
	public R removeById(@RequestBody Long[] ids) {
		return aiModelService.removeModel(CollUtil.toList(ids));
	}

	/**
	 * 导出模型配置到Excel 将选中的模型配置导出为Excel文件
	 * @param aiModel 查询条件
	 * @param ids 指定要导出的模型ID数组
	 * @return Excel文件流
	 */
	@ResponseExcel
	@GetMapping("/export")
	@HasPermission("knowledge_aiModel_export")
	public List<AiModelEntity> export(AiModelEntity aiModel, Long[] ids) {
		return aiModelService.maskModelsForView(aiModelService
			.list(Wrappers.lambdaQuery(aiModel).in(ArrayUtil.isNotEmpty(ids), AiModelEntity::getId, ids)));
	}

	/**
	 * 获取Ollama模型列表 从指定的Ollama服务器动态获取可用模型列表
	 * @param baseUrl Ollama服务器的基础URL地址
	 * @return 模型列表
	 */
	@Operation(summary = "获取Ollama模型列表", description = "从Ollama服务器获取可用的模型列表")
	@GetMapping("/ollama/models")
	@HasPermission("knowledge_aiModel_view")
	public R getOllamaModels(@RequestParam String baseUrl) {
		return aiModelService.getOllamaModels(baseUrl);
	}

}
