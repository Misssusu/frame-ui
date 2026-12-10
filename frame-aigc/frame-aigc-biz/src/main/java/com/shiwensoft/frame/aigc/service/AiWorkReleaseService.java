package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.entity.AiWorkReleaseEntity;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.springframework.http.ResponseEntity;

import java.io.InputStream;

/** PigWork 桌面版本：上传更新包或安装包、发布撤回，并作为 electron-updater 的 generic 更新源。 */
public interface AiWorkReleaseService extends IService<AiWorkReleaseEntity> {

	/**
	 * 上传更新包或安装包，创建草稿；全量模式也可追加已发布版本缺失的文件。
	 * @param fileName {@code pigwork-update-<平台>-<版本>.zip} 走增量，CI 安装包原始文件名走全量
	 * @param body 文件原始字节流
	 * @return 新草稿或追加后的记录
	 * @throws CheckedException 文件名、清单、大小或摘要不合规，版本冲突、同版本正在操作或存储失败
	 */
	AiWorkReleaseEntity upload(String fileName, InputStream body);

	/**
	 * 修改版本说明。
	 * @param id 记录 ID
	 * @param releaseNotes 版本说明，可空
	 * @throws CheckedException 记录不存在、说明超过 2000 字或同版本正在操作
	 */
	void updateNotes(Long id, String releaseNotes);

	/**
	 * 发布草稿。
	 * @param id 记录 ID
	 * @throws CheckedException 记录不存在、非草稿或同版本正在操作
	 */
	void publish(Long id);

	/**
	 * 撤回已发布版本，保留文件供后续版本差分使用。
	 * @param id 记录 ID
	 * @throws CheckedException 记录不存在、非发布状态或同版本正在操作
	 */
	void revoke(Long id);

	/**
	 * 删除草稿或已撤回版本及其文件。
	 * @param id 记录 ID
	 * @throws CheckedException 记录不存在、已发布、同版本正在操作或文件删除失败
	 */
	void delete(Long id);

	/**
	 * 按数值版本从新到旧选择匹配平台和架构的已发布全量安装器，不包含增量包和 blockmap。
	 * @param platform 非 null 平台：windows、mac 或 linux
	 * @param arch 非 null 架构：x64 或 arm64
	 * @return 安装器版本和文件名；参数不支持或无匹配安装器时返回 null
	 */
	Installer latestInstaller(String platform, String arch);

	/**
	 * 首次安装展示信息，不包含存储地址或预签名信息。
	 *
	 * @param version 安装器所属的已发布版本号
	 * @param fileName 匹配平台和架构的安装器文件名
	 */
	record Installer(String version, String fileName) {
	}

	/**
	 * 更新源：返回 latest*.yml，或安装包、blockmap 文件。
	 * @param fileName 请求的文件名
	 * @return yml 文本、302 预签名地址或可按 Range 读取的本地文件；不存在时 404
	 */
	ResponseEntity<?> feed(String fileName);

}
