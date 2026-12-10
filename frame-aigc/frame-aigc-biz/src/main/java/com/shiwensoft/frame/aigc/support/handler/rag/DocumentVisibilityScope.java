package com.shiwensoft.frame.aigc.support.handler.rag;

import cn.hutool.core.collection.CollUtil;

import java.util.List;
import java.util.Objects;

/**
 * 当前调用方在知识库内的文档可见范围。
 *
 * @param mode 范围模式
 * @param documentIds 限定的文档ID，仅 {@link Mode#RESTRICTED_IDS} 模式使用
 * @author frame
 * @date 2026-08-10
 */
public record DocumentVisibilityScope(Mode mode, List<Long> documentIds) {

	/**
	 * 可见范围模式。
	 */
	public enum Mode {

		/** 不需要追加文档过滤。 */
		UNRESTRICTED,
		/** 仅允许指定文档。 */
		RESTRICTED_IDS,
		/** 不允许召回任何文档。 */
		DENY_ALL

	}

	/**
	 * 校验可见范围模式与文档ID组合，并将文档ID复制为不可变快照。
	 *
	 * @param mode 范围模式，不能为空
	 * @param documentIds 文档ID列表，不能为空且不能包含空元素
	 * @throws NullPointerException 当模式、文档ID列表或列表元素为 {@code null} 时抛出
	 * @throws IllegalArgumentException 当限定模式没有文档ID，或非限定模式携带文档ID时抛出
	 */
	public DocumentVisibilityScope {
		Objects.requireNonNull(mode, "mode");
		documentIds = List.copyOf(documentIds);
		if (mode == Mode.RESTRICTED_IDS && CollUtil.isEmpty(documentIds)) {
			throw new IllegalArgumentException("RESTRICTED_IDS 模式必须包含文档ID");
		}
		if (mode != Mode.RESTRICTED_IDS && CollUtil.isNotEmpty(documentIds)) {
			throw new IllegalArgumentException("仅 RESTRICTED_IDS 模式允许包含文档ID");
		}
	}

	/**
	 * 创建无限制范围。
	 *
	 * @return 无限制范围
	 */
	public static DocumentVisibilityScope unrestricted() {
		return new DocumentVisibilityScope(Mode.UNRESTRICTED, List.of());
	}

	/**
	 * 创建文档ID限定范围。
	 *
	 * @param documentIds 可见文档ID
	 * @return 文档ID限定范围
	 * @throws NullPointerException 当文档ID列表或列表元素为 {@code null} 时抛出
	 * @throws IllegalArgumentException 当文档ID列表为空时抛出
	 */
	public static DocumentVisibilityScope restrictedIds(List<Long> documentIds) {
		return new DocumentVisibilityScope(Mode.RESTRICTED_IDS, documentIds);
	}

	/**
	 * 创建禁止访问范围。
	 *
	 * @return 禁止访问范围
	 */
	public static DocumentVisibilityScope denyAll() {
		return new DocumentVisibilityScope(Mode.DENY_ALL, List.of());
	}

}
