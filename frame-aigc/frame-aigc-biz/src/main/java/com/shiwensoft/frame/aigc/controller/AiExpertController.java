package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.entity.AiExpertEntity;
import com.shiwensoft.frame.aigc.support.expert.AiExpertService;
import com.shiwensoft.frame.aigc.support.expert.AiExpertImportService;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import com.shiwensoft.frame.aigc.dto.AiResourceSortDTO;

/**
 * 专家管理配置接口。
 * <p>
 * 管理端维护专家目录；PigWork 通过 {@code /desktop/list} 同步，列表均包含停用项以便解释不可用引用。
 * 写操作需要对应权限，删除后引用该专家的专家团不会级联删除。
 *
 * @author frame
 * @date 2026-09-11
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiExpert")
@Tag(description = "aiExpert", name = "专家管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiExpertController {

	private final AiExpertService service;

	private final AiExpertImportService importer;

	/**
	 * 导入 WorkBuddy 专家或专家团压缩包。失败时整包回滚，不覆盖同名已有配置。
	 * @param file ZIP、tar.gz 或 tgz，须不超过 10MB
	 * @return 导入结果，含主记录 ID、类型、写入条数与关联 Skill 数
	 * @throws IOException 读取上传流失败时
	 */
	@Operation(summary = "导入 WorkBuddy 专家或专家团压缩包")
	@PostMapping("/import")
	@SysLog("导入专家压缩包")
	@HasPermission("knowledge_aiExpert_add")
	public R<AiExpertImportService.ImportResult> importPackage(@RequestParam("file") MultipartFile file)
			throws IOException {
		return R.ok(importer.importPackage(file));
	}

	/**
	 * 查询当前租户全部未删除的专家管理，含停用项，供管理端列表筛选。
	 * @return 专家定义列表，可能为空，不含已逻辑删除记录
	 */
	@Operation(summary = "查询专家列表（含停用）")
	@GetMapping("/list")
	@HasPermission("knowledge_aiExpert_view")
	public R<List<AiExpertEntity>> list() {
		return R.ok(service.catalog());
	}

	/**
	 * 查询 PigWork 可同步的专家目录。
	 * <p>
	 * 与管理端列表相同，包含停用定义，便于桌面端提示引用不可用的原因；不在此过滤启用状态。
	 * @return 专家定义列表，可能为空，不含已逻辑删除记录
	 */
	@Operation(summary = "查询 PigWork 可同步的专家列表（含停用）")
	@GetMapping("/desktop/list")
	@HasPermission("knowledge_aiExpert_view")
	public R<List<AiExpertEntity>> desktopList() {
		return R.ok(service.catalog());
	}

	/**
	 * 新增专家或专家团。客户端传入的主键与审计字段会被丢弃。
	 * @param body 待新增定义，{@code kind} 创建后不可再改
	 * @return {@code true} 表示写入成功
	 */
	@Operation(summary = "新增专家配置")
	@PostMapping
	@SysLog("新增专家配置")
	@HasPermission("knowledge_aiExpert_add")
	public R<Boolean> create(@Valid @RequestBody AiExpertEntity body) {
		return R.ok(service.saveDefinition(body, false));
	}

	/**
	 * 修改专家或专家团。不允许更改 {@code kind}；审计字段由服务端覆盖。
	 * @param body 待更新定义，必须包含已存在的 {@code expertId}
	 * @return {@code true} 表示更新成功
	 */
	@Operation(summary = "修改专家配置")
	@PutMapping
	@SysLog("修改专家配置")
	@HasPermission("knowledge_aiExpert_edit")
	public R<Boolean> update(@Valid @RequestBody AiExpertEntity body) {
		return R.ok(service.saveDefinition(body, true));
	}

	/**
	 * 逻辑删除专家或专家团。引用该专家的专家团不会级联删除，同步后不可启动新任务。
	 * @param id 专家主键
	 * @return {@code true} 表示删除成功
	 */
	@Operation(summary = "删除专家配置")
	@DeleteMapping("/{id}")
	@SysLog("删除专家配置")
	@HasPermission("knowledge_aiExpert_del")
	public R<Boolean> delete(@PathVariable String id) {
		return R.ok(service.removeById(id));
	}

	/**
	 * 调整当前租户专家或专家团的完整顺序，包含停用项；任一写入失败全部回滚。
	 * @param body 非空请求，ids 必须无重复且覆盖指定类型全部未删除记录
	 * @return 全部顺序保存成功时为 true
	 * @throws com.shiwensoft.frame.common.core.exception.CheckedException 类型不支持、目录变化或写入失败时
	 */
	@Operation(summary = "调整专家或专家团排序")
	@PutMapping("/sort")
	@SysLog("调整资源排序")
	@HasPermission("knowledge_aiExpert_edit")
	public R<Boolean> sort(@Valid @RequestBody AiResourceSortDTO body) {
		return R.ok(service.sortResources(body));
	}

}
