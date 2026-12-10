package com.shiwensoft.frame.aigc.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

/** PigWork 操作系统与 CI 发布文件约定。 */
@Getter
@RequiredArgsConstructor
public enum AiWorkPlatformEnum {

	/** Windows。 */
	WINDOWS("windows", "win", "latest.yml", List.of(AiWorkPackageFormatEnum.EXE)),
	/** macOS。 */
	MAC("mac", "mac", "latest-mac.yml", List.of(AiWorkPackageFormatEnum.DMG)),
	/** Linux。 */
	LINUX("linux", "linux", "latest-linux.yml",
			List.of(AiWorkPackageFormatEnum.APP_IMAGE, AiWorkPackageFormatEnum.DEB));

	/** 接口与数据库中的平台值。 */
	private final String code;

	/** 安装文件名中的系统前缀。 */
	private final String filePrefix;

	/** 自动更新清单名。 */
	private final String channelFile;

	/** 首次安装允许的文件格式。 */
	private final List<AiWorkPackageFormatEnum> installerFormats;

}
