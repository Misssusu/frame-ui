package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiWorkReleaseEntity;
import com.shiwensoft.frame.aigc.service.AiWorkReleaseService;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Objects;

/** PigWork 桌面版本管理，以及供 electron-updater 使用的免登录更新源。 */
@RestController
@RequestMapping("/ai-work-release")
@Tag(name = "PigWork 桌面版本")
@RequiredArgsConstructor
public class AiWorkReleaseController {

	private final AiWorkReleaseService service;

	/**
	 * 分页查询版本。
	 * @param page 分页参数
	 * @param query 按平台、状态筛选
	 * @return 版本分页
	 */
	@Operation(summary = "分页查询 PigWork 版本")
	@HasPermission("knowledge_ai_work_release_view")
	@GetMapping("/page")
	public R<IPage<AiWorkReleaseEntity>> getPage(@ParameterObject Page<AiWorkReleaseEntity> page,
			@ParameterObject AiWorkReleaseEntity query) {
		return R.ok(service.page(page,
				Wrappers.<AiWorkReleaseEntity>lambdaQuery()
					.eq(Objects.nonNull(query.getPlatform()), AiWorkReleaseEntity::getPlatform, query.getPlatform())
					.eq(Objects.nonNull(query.getStatus()), AiWorkReleaseEntity::getStatus, query.getStatus())
					.orderByDesc(AiWorkReleaseEntity::getCreateTime)));
	}

	/**
	 * 上传 zip 更新包（增量）或安装包（全量）。请求体为文件原始字节流，不带查询参数，避免加解密过滤器把请求体整个读进内存。
	 * @param fileName 文件名，决定增量或全量
	 * @param request 读取原始请求体
	 * @return 新草稿或追加后的全量记录
	 * @throws IOException 请求体无法读取时抛出
	 * @throws CheckedException 文件不合规、版本冲突、存储失败时抛出
	 */
	@Operation(summary = "上传 PigWork 更新包或安装包")
	@SysLog("上传 PigWork 版本")
	@HasPermission("knowledge_ai_work_release_add")
	@PutMapping("/upload/{fileName}")
	public R<AiWorkReleaseEntity> upload(@PathVariable String fileName, HttpServletRequest request) throws IOException {
		return R.ok(service.upload(fileName, request.getInputStream()));
	}

	/**
	 * 修改版本说明。
	 * @param release 只读取 id、releaseNotes
	 * @return 成功结果
	 * @throws CheckedException 版本不存在、说明超过 2000 字或同版本正在操作
	 */
	@Operation(summary = "修改 PigWork 版本说明")
	@SysLog("修改 PigWork 版本说明")
	@HasPermission("knowledge_ai_work_release_edit")
	@PutMapping
	public R<Void> update(@RequestBody AiWorkReleaseEntity release) {
		service.updateNotes(release.getId(), release.getReleaseNotes());
		return R.ok();
	}

	/**
	 * 发布草稿。
	 * @param id 记录 ID
	 * @return 成功结果
	 * @throws CheckedException 版本不存在、非草稿或同版本正在操作
	 */
	@Operation(summary = "发布 PigWork 版本")
	@SysLog("发布 PigWork 版本")
	@HasPermission("knowledge_ai_work_release_edit")
	@PutMapping("/{id}/publish")
	public R<Void> publish(@PathVariable Long id) {
		service.publish(id);
		return R.ok();
	}

	/**
	 * 撤回已发布版本。
	 * @param id 记录 ID
	 * @return 成功结果
	 * @throws CheckedException 版本不存在、非发布状态或同版本正在操作
	 */
	@Operation(summary = "撤回 PigWork 版本")
	@SysLog("撤回 PigWork 版本")
	@HasPermission("knowledge_ai_work_release_edit")
	@PutMapping("/{id}/revoke")
	public R<Void> revoke(@PathVariable Long id) {
		service.revoke(id);
		return R.ok();
	}

	/**
	 * 删除草稿或已撤回版本及其文件。
	 * @param id 记录 ID
	 * @return 成功结果
	 * @throws CheckedException 版本不存在、已发布、同版本正在操作或文件删除失败
	 */
	@Operation(summary = "删除 PigWork 版本")
	@SysLog("删除 PigWork 版本")
	@HasPermission("knowledge_ai_work_release_del")
	@DeleteMapping("/{id}")
	public R<Void> delete(@PathVariable Long id) {
		service.delete(id);
		return R.ok();
	}

	/**
	 * 查询最新已发布的全量安装器，供具有版本查看权限的管理端生成首次安装链接。
	 * @param platform 平台：windows、mac 或 linux
	 * @param arch 架构：x64 或 arm64
	 * @return 安装器版本和文件名；参数不支持或无匹配安装器时 data 为 null
	 */
	@Operation(summary = "查询首次安装包")
	@HasPermission("knowledge_ai_work_release_view")
	@GetMapping("/installer/{platform}/{arch}")
	public R<AiWorkReleaseService.Installer> installer(@PathVariable String platform, @PathVariable String arch) {
		return R.ok(service.latestInstaller(platform, arch));
	}

	/**
	 * 免登录下载入口，每次解析最新已发布的全量安装器；相对重定向保留外部路径前缀。
	 * @param platform 平台：windows、mac 或 linux
	 * @param arch 架构：x64 或 arm64
	 * @return 匹配时返回指向更新源文件的 302，否则返回 404；两者均禁止缓存
	 */
	@Operation(summary = "下载最新全量安装包")
	@Inner(false)
	@NoEncrypt
	@GetMapping("/download/{platform}/{arch}")
	public ResponseEntity<Void> download(@PathVariable String platform, @PathVariable String arch) {
		AiWorkReleaseService.Installer installer = service.latestInstaller(platform, arch);
		if (Objects.isNull(installer)) {
			return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
		}
		return ResponseEntity.status(HttpStatus.FOUND)
			.cacheControl(CacheControl.noStore())
			.location(UriComponentsBuilder.fromPath("../../feed").pathSegment(installer.fileName()).build().toUri())
			.build();
	}

	/**
	 * electron-updater generic 更新源：latest*.yml、安装包和 blockmap，登录前即可检查更新。
	 * @param fileName 文件名
	 * @return yml、302 预签名地址或本地文件
	 */
	@Operation(summary = "PigWork 更新源")
	@Inner(false)
	@NoEncrypt
	@GetMapping("/feed/{fileName}")
	public ResponseEntity<?> feed(@PathVariable String fileName) {
		return service.feed(fileName);
	}

}
