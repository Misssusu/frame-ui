package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.common.core.util.R;
import feign.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AipptDocumentFileStore {
	private final RemoteFileService remoteFileService;
	private final AipptOnlyOfficeProperties properties;

	public String upload(Long projectId, String key, byte[] bytes) {
		String filename = "aippt-" + projectId + "-" + key + ".pptx";
		return upload(filename, AipptConstants.PPTX_CONTENT_TYPE, bytes,
				"PPTX 文件上传失败");
	}

	public String uploadCover(Long projectId, String key, byte[] bytes) {
		String filename = "aippt-" + projectId + "-" + key + "-cover.jpg";
		return upload(filename, "image/jpeg", bytes, "PPTX 封面上传失败");
	}

	private String upload(String filename, String contentType, byte[] bytes, String errorMessage) {
		R<?> response = remoteFileService.innerUpload(new ByteArrayMultipartFile(filename, filename, contentType, bytes),
				filename);
		if (response == null || !response.isOk() || !(response.getData() instanceof Map<?, ?> data)
				|| !(data.get("url") instanceof String url) || StrUtil.isBlank(url)) {
			throw new AipptDataException(errorMessage);
		}
		return url;
	}

	public byte[] read(String url) {
		try (Response response = remoteFileService.getFile(url)) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw new AipptDataException("PPTX 文件读取失败");
			}
			return readBounded(response.body().asInputStream());
		}
		catch (IOException exception) {
			throw new AipptDataException("PPTX 文件读取失败", exception);
		}
	}

	public byte[] readBounded(InputStream input) throws IOException {
		long max = properties.getMaxFileSize().toBytes();
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int read;
		while ((read = input.read(buffer)) != -1) {
			if ((long) output.size() + read > max) throw new AipptDataException("PPTX 文件超过大小限制");
			output.write(buffer, 0, read);
		}
		return output.toByteArray();
	}
}
