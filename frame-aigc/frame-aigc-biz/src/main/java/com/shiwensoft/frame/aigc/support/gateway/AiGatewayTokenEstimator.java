package com.shiwensoft.frame.aigc.support.gateway;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 用于额度预占的保守 Token 估算器。
 * <p>
 * UTF-8 字节数是兼容未知分词器的保守上界；已知模型族单独记录估算器名称，便于后续替换实现。
 *
 * @author frame
 * @date 2026/08/15
 */
@Component
public class AiGatewayTokenEstimator {

	private static final String VERSION = "1";

	/**
	 * 按请求 JSON 的 Unicode 码点数估算输入 Token，作为未知分词器的保守上界。
	 * @param request 已解析的请求体，允许为 null；当前不参与计数，仅保留给后续模型族规则
	 * @param requestBody 原始请求字节，null 或空时按 1 Token 计
	 * @param modelName 模型名，用于选择估算器名称，允许为 blank
	 * @return 估算结果，promptTokens 至少为 1
	 */
	public Estimate estimate(JsonNode request, byte[] requestBody, String modelName) {
		String text = requestBody == null || requestBody.length == 0 ? StrUtil.EMPTY
				: new String(requestBody, StandardCharsets.UTF_8);
		long tokens = Math.max(1L, text.codePointCount(0, text.length()));
		return new Estimate(tokens, estimatorName(modelName), VERSION);
	}

	private String estimatorName(String modelName) {
		String normalized = StrUtil.blankToDefault(modelName, StrUtil.EMPTY).toLowerCase(Locale.ROOT);
		if (normalized.startsWith("gpt-") || normalized.startsWith("o1") || normalized.startsWith("o3")) {
			return "openai-char-upper-bound";
		}
		if (normalized.startsWith("qwen")) {
			return "qwen-char-upper-bound";
		}
		if (normalized.startsWith("deepseek")) {
			return "deepseek-char-upper-bound";
		}
		return "generic-char-upper-bound";
	}

	public record Estimate(long promptTokens, String name, String version) {
	}

}
