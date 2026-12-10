package com.shiwensoft.frame.aigc.support.util;

import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 技能附件内容编解码。
 * <p>
 * UTF-8 文本按原文保存，便于预览；无法按 UTF-8 无损解码或含 NUL 的字节按 Base64 保存。 导出与桌面端安装必须经 {@link #decode}
 * 还原原始字节。
 *
 * @author frame
 * @date 2026-09-12
 */
public final class SkillFileContent {

	private SkillFileContent() {
	}

	/**
	 * 尝试将字节解码为不含 NUL 的 UTF-8 文本。
	 * @param bytes 原始文件字节，不可为 null
	 * @return UTF-8 文本；非法 UTF-8 或含 NUL 时返回 {@code null}
	 */
	public static String text(byte[] bytes) {
		try {
			String value = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
			return value.indexOf('\0') < 0 ? value : null;
		}
		catch (CharacterCodingException e) {
			return null;
		}
	}

	/**
	 * 按原始字节写入附件实体的内容与编码字段。
	 * @param file 待写入的附件实体，不可为 null
	 * @param bytes 原始文件字节，不可为 null
	 */
	public static void encode(AiSkillsFileEntity file, byte[] bytes) {
		String value = text(bytes);
		file.setContentEncoding(value == null ? "base64" : "utf8");
		file.setFileContent(value == null ? Base64.getEncoder().encodeToString(bytes) : value);
	}

	/**
	 * 按 {@code contentEncoding} 还原附件原始字节。历史空编码视为 utf8。
	 * @param file 已持久化的附件，utf8 时 {@code fileContent} 不可为 null
	 * @return 原始字节
	 * @throws IllegalArgumentException 编码不是 utf8、空（历史默认）或 base64，或 Base64 内容无法解码
	 */
	public static byte[] decode(AiSkillsFileEntity file) {
		if ("base64".equals(file.getContentEncoding())) {
			return Base64.getDecoder().decode(file.getFileContent());
		}
		if (file.getContentEncoding() != null && !"utf8".equals(file.getContentEncoding())) {
			throw new IllegalArgumentException("不支持的附件编码：" + file.getContentEncoding());
		}
		return file.getFileContent().getBytes(StandardCharsets.UTF_8);
	}

}
