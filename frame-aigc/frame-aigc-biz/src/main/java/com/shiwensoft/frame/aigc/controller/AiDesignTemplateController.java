package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.entity.AiDesignTemplateEntity;
import com.shiwensoft.frame.aigc.support.design.AiDesignTemplateService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.shiwensoft.frame.aigc.dto.AiResourceSortDTO;

/** 资源管理中的 PPT、海报模板；复用资源入口的既有权限。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiDesignTemplate")
@Tag(name = "创意设计模板", description = "aiDesignTemplate")
public class AiDesignTemplateController {

	private final AiDesignTemplateService service;

	/**
	 * 查询管理端模板目录，包含当前租户的停用项，按展示顺序及主键升序排列。
	 * @return 未删除模板列表，可为空
	 */
	@Operation(summary = "查询模板列表（含停用）")
	@GetMapping("/list")
	@HasPermission("knowledge_aiExpert_view")
	public R<List<AiDesignTemplateEntity>> list() {
		return R.ok(service.catalog(false));
	}

	/**
	 * 查询桌面端可用模板目录，仅包含当前租户启用且未删除的模板。
	 * @return 按展示顺序及主键升序排列的模板列表，可为空
	 */
	@Operation(summary = "查询桌面端可用模板")
	@GetMapping("/desktop/list")
	@HasPermission("knowledge_aiExpert_view")
	public R<List<AiDesignTemplateEntity>> desktopList() {
		return R.ok(service.catalog(true));
	}

	/**
	 * 新增模板，忽略客户端主键、顺序及审计字段，并追加到对应类型末尾。
	 * @param body 通过校验的非空模板定义
	 * @return 是否新增成功
	 * @throws CheckedException 封面 URL 非法时
	 */
	@Operation(summary = "新增创意设计模板")
	@PostMapping
	@SysLog("新增创意设计模板")
	@HasPermission("knowledge_aiExpert_add")
	public R<Boolean> create(@Valid @RequestBody AiDesignTemplateEntity body) {
		return R.ok(service.saveDefinition(body, false));
	}

	/**
	 * 修改当前租户已有模板，保留类型与顺序，审计字段由框架维护。
	 * @param body 非空模板定义，id 必须为当前租户已有模板
	 * @return 是否更新成功
	 * @throws CheckedException URL 非法、模板不存在或试图更改类型时
	 */
	@Operation(summary = "修改创意设计模板")
	@PutMapping
	@SysLog("修改创意设计模板")
	@HasPermission("knowledge_aiExpert_edit")
	public R<Boolean> update(@Valid @RequestBody AiDesignTemplateEntity body) {
		return R.ok(service.saveDefinition(body, true));
	}

	/**
	 * 逻辑删除当前租户模板，后续桌面端目录不再返回该模板。
	 * @param id 待删除模板主键
	 * @return 删除成功为 true，记录不存在或已删除为 false
	 */
	@Operation(summary = "删除创意设计模板")
	@DeleteMapping("/{id}")
	@SysLog("删除创意设计模板")
	@HasPermission("knowledge_aiExpert_del")
	public R<Boolean> delete(@PathVariable String id) {
		return R.ok(service.removeById(id));
	}

	/**
	 * 事务内调整当前租户一个类型的全部资源顺序，包含停用项。
	 * @param body 非空排序请求，ids 必须无重复且完整覆盖当前类型
	 * @return 全部顺序保存成功时为 true
	 * @throws CheckedException 类型不支持、目录已变化或任一更新失败时，全部回滚
	 */
	@Operation(summary = "调整模板排序")
	@PutMapping("/sort")
	@SysLog("调整资源排序")
	@HasPermission("knowledge_aiExpert_edit")
	public R<Boolean> sort(@Valid @RequestBody AiResourceSortDTO body) {
		return R.ok(service.sortResources(body));
	}

}
