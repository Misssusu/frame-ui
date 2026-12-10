package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

import cn.hutool.core.img.ImgUtil;
import cn.hutool.core.io.FileMagicNumber;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import feign.Response;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 将 AI Flow 运行参数中的图片/PDF引用规范化为模型可消费的图片列表。
 */
@Component
@RequiredArgsConstructor
public class AiFlowMediaService {

	static final int MAX_FILES = 5;

	static final int MAX_IMAGES = 5;

	static final long MAX_TOTAL_BYTES = 10L * 1024 * 1024;

	private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "pdf");

	private final RemoteFileService remoteFileService;

	private final AiKnowledgeProperties properties;

	/**
	 * 将运行参数中的附件引用下载并规范化为模型可消费的图片列表。
	 * <p>
	 * {@code parameter} 必须是非空 {@link Collection}，元素为 {@link AiFlowMediaRef}
	 * 或可转换为该结构的 Map。最多 {@value #MAX_FILES} 个文件、合计不超过 10MB；JPG/PNG 各计
	 * 1 张，PDF 按页渲染，渲染后合计不能超过 {@value #MAX_IMAGES} 张。
	 * @param parameter 绑定到 LLM {@code mediaInput} 的运行时附件数组，不能为 null
	 * @return 按上传顺序排列、不可变的图片列表，长度 1–{@value #MAX_IMAGES}
	 * @throws FlowException 参数不是非空数组、文件数/体积超限、扩展名或内容不合法、下载失败、PDF
	 * 解析失败，或渲染后超过图片上限
	 */
	public List<AiFlowMedia> resolve(Object parameter) {
		if (!(parameter instanceof Collection<?> values) || values.isEmpty()) {
			throw FlowException.invalidParam("多模态输入必须是非空附件数组");
		}
		if (values.size() > MAX_FILES) {
			throw FlowException.invalidParam("图片/PDF最多上传5个文件");
		}

		List<SourceMedia> sources = new ArrayList<>(values.size());
		long totalBytes = 0;
		for (Object value : values) {
			AiFlowMediaRef reference = toReference(value);
			validateReference(reference);
			byte[] bytes = download(reference, MAX_TOTAL_BYTES - totalBytes);
			totalBytes += bytes.length;
			sources.add(new SourceMedia(reference, bytes));
		}

		List<AiFlowMedia> result = new ArrayList<>(MAX_IMAGES);
		for (SourceMedia source : sources) {
			appendMedia(source, result);
		}
		if (result.isEmpty()) {
			throw FlowException.invalidParam("多模态输入未解析到可用图片");
		}
		return List.copyOf(result);
	}

	private AiFlowMediaRef toReference(Object value) {
		try {
			return JSONUtil.toBean(JSONUtil.toJsonStr(value), AiFlowMediaRef.class);
		}
		catch (Exception exception) {
			throw FlowException.invalidParam("多模态附件参数格式无效", exception);
		}
	}

	private void validateReference(AiFlowMediaRef reference) {
		if (reference == null || StrUtil.isBlank(reference.getFileName())
				|| StrUtil.isBlank(reference.getOriginalName())) {
			throw FlowException.invalidParam("多模态附件缺少文件标识或原文件名");
		}
		String extension = extension(reference);
		if (!SUPPORTED_EXTENSIONS.contains(extension)) {
			throw FlowException.invalidParam(StrUtil.format("附件“{}”仅支持JPG、PNG或PDF", reference.getOriginalName()));
		}
	}

	private byte[] download(AiFlowMediaRef reference, long remainingBytes) {
		if (remainingBytes <= 0) {
			throw FlowException.invalidParam("图片/PDF总大小不能超过10MB");
		}
		try (Response response = remoteFileService.getFile(reference.getFileName())) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw FlowException.invalidParam(StrUtil.format("附件“{}”下载失败", reference.getOriginalName()));
			}
			try (InputStream input = response.body().asInputStream()) {
				int limit = Math.toIntExact(remainingBytes);
				byte[] bytes = IoUtil.readBytes(input, limit + 1);
				if (bytes.length > limit) {
					throw FlowException.invalidParam("图片/PDF总大小不能超过10MB");
				}
				return bytes;
			}
		}
		catch (FlowException exception) {
			throw exception;
		}
		catch (Exception exception) {
			throw FlowException.invalidParam(StrUtil.format("附件“{}”下载失败", reference.getOriginalName()),
					exception);
		}
	}

	private void appendMedia(SourceMedia source, List<AiFlowMedia> result) {
		FileMagicNumber magic = FileMagicNumber.getMagicNumber(source.bytes());
		FileMagicNumber expected = switch (extension(source.reference())) {
			case "jpg", "jpeg" -> FileMagicNumber.JPEG;
			case "png" -> FileMagicNumber.PNG;
			case "pdf" -> FileMagicNumber.PDF;
			default -> FileMagicNumber.UNKNOWN;
		};
		if (magic != expected) {
			throw formatMismatch(source.reference());
		}
		if (magic == FileMagicNumber.PDF) {
			appendPdf(source, result);
			return;
		}
		if (ImgUtil.read(new ByteArrayInputStream(source.bytes())) == null) {
			throw formatMismatch(source.reference());
		}
		if (result.size() >= MAX_IMAGES) {
			throw imageLimitExceeded();
		}
		result.add(new AiFlowMedia(source.bytes(), magic.getMimeType()));
	}

	private void appendPdf(SourceMedia source, List<AiFlowMedia> result) {
		try (PDDocument document = Loader.loadPDF(source.bytes())) {
			if (document.getNumberOfPages() <= 0) {
				throw formatMismatch(source.reference());
			}
			if (document.getNumberOfPages() > MAX_IMAGES - result.size()) {
				throw imageLimitExceeded();
			}
			PDFRenderer renderer = new PDFRenderer(document);
			for (int page = 0; page < document.getNumberOfPages(); page++) {
				BufferedImage image = renderer.renderImageWithDPI(page, properties.getVision().getDpi());
				byte[] png = ImgUtil.toBytes(image, ImgUtil.IMAGE_TYPE_PNG);
				if (ArrayUtil.isEmpty(png)) {
					throw formatMismatch(source.reference());
				}
				result.add(new AiFlowMedia(png, FileMagicNumber.PNG.getMimeType()));
			}
		}
		catch (FlowException exception) {
			throw exception;
		}
		catch (Exception exception) {
			throw FlowException.invalidParam(StrUtil.format("附件“{}”PDF解析失败", source.reference().getOriginalName()),
					exception);
		}
	}

	private String extension(AiFlowMediaRef reference) {
		return FileUtil.extName(reference.getOriginalName()).toLowerCase(Locale.ROOT);
	}

	private FlowException formatMismatch(AiFlowMediaRef reference) {
		return FlowException.invalidParam(StrUtil.format("附件“{}”的扩展名与实际内容不一致", reference.getOriginalName()));
	}

	private FlowException imageLimitExceeded() {
		return FlowException.invalidParam("图片/PDF渲染后不能超过5张");
	}

	private record SourceMedia(AiFlowMediaRef reference, byte[] bytes) {
	}

}
