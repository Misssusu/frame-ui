package com.shiwensoft.frame.aigc.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** PigWork 发布文件格式；ZIP 参与自动更新，但不作为首次安装器。 */
@Getter
@RequiredArgsConstructor
public enum AiWorkPackageFormatEnum {

	/** Windows 安装器。 */
	EXE("exe"),
	/** macOS 安装器。 */
	DMG("dmg"),
	/** 自动更新压缩包。 */
	ZIP("zip"),
	/** Linux AppImage 安装器。 */
	APP_IMAGE("AppImage"),
	/** Linux Debian 安装器。 */
	DEB("deb");

	/** 区分大小写的文件扩展名，不含点。 */
	private final String extension;

}
