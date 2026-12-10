package com.shiwensoft.frame.aigc.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

/** PigWork CPU 架构及 CI 文件名中的兼容别名。 */
@Getter
@RequiredArgsConstructor
public enum AiWorkArchitectureEnum {

	/** 64 位 x86。 */
	X64("x64", List.of("x64", "amd64", "x86_64")),
	/** 64 位 ARM。 */
	ARM64("arm64", List.of("arm64"));

	/** 对外接口接受的架构值。 */
	private final String code;

	/** 文件名接受的架构值，包含标准值。 */
	private final List<String> fileAliases;

}
