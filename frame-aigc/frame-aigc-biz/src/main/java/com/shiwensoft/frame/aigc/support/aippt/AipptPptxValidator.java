package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Component
@RequiredArgsConstructor
public class AipptPptxValidator {
	private static final int MAX_ENTRIES = 10000;
	private final AipptOnlyOfficeProperties properties;

	public void validate(String filename, byte[] bytes) {
		if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".pptx")) {
			throw new AipptBadRequestException("仅支持 PPTX 文件");
		}
		if (bytes == null || bytes.length == 0 || bytes.length > properties.getMaxFileSize().toBytes()) {
			throw new AipptBadRequestException("PPTX 文件为空或超过大小限制");
		}
		boolean contentTypes = false;
		boolean presentation = false;
		boolean slide = false;
		int entries = 0;
		long expanded = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			ZipEntry entry;
			byte[] buffer = new byte[8192];
			while ((entry = zip.getNextEntry()) != null) {
				if (++entries > MAX_ENTRIES || entry.getName().contains("..") || entry.getName().startsWith("/")) {
					throw new AipptBadRequestException("PPTX 压缩包结构不安全");
				}
				int read;
				while ((read = zip.read(buffer)) != -1) {
					expanded += read;
					if (expanded > properties.getMaxFileSize().toBytes() * 5) {
						throw new AipptBadRequestException("PPTX 解压内容超过限制");
					}
				}
				contentTypes |= "[Content_Types].xml".equals(entry.getName());
				presentation |= "ppt/presentation.xml".equals(entry.getName());
				slide |= entry.getName().matches("ppt/slides/slide\\d+\\.xml");
			}
		}
		catch (IOException exception) {
			throw new AipptBadRequestException("PPTX 文件无法读取");
		}
		if (!contentTypes || !presentation || !slide) {
			throw new AipptBadRequestException("PPTX 文件结构不完整");
		}
	}
}
