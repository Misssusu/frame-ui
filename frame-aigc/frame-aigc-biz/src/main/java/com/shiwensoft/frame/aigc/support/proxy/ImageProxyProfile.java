package com.shiwensoft.frame.aigc.support.proxy;

import cn.hutool.core.util.StrUtil;

import java.util.List;

/**
 * PigWork 图片代理的脱敏能力档案。
 * <p>
 * 尺寸由提示词描述，不作为独立入参；目录仍保留空的 sizes / defaultSize 字段以兼容既有契约。
 *
 * @author frame
 * @date 2026/08/19
 */
public interface ImageProxyProfile {

	/** @return 稳定档案 ID */
	String id();

	/** @return 图片请求协议 */
	ImageProxyProtocol protocol();

	/** @return 最大参考图数量 */
	int maxReferenceImages();

	/** @return 目录兼容字段，固定为空列表 */
	default List<String> sizes() {
		return List.of();
	}

	/** @return 目录兼容字段，固定为空串 */
	default String defaultSize() {
		return StrUtil.EMPTY;
	}

	/** @return 支持的输出格式 */
	List<String> outputFormats();

	/** @return 是否支持空间编辑 */
	boolean spatialEditing();

	/** @return 是否支持画布扩展 */
	boolean canvasExpansion();

	/** @return 是否支持组图控制参数 */
	boolean sequentialControlSupported();

	/** @return 网关额度预占使用的最大输出 Token */
	int maxOutputTokens();

}
