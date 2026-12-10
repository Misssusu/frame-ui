package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * AI 投标源文档解析器。
 */
@Component
public class AiTenderSourceDocumentParser {

	/** 最大上传字节数 */
	public static final long MAX_FILE_BYTES = 50L * 1024 * 1024;

	/** 最大解析正文字符数 */
	public static final int MAX_CONTENT_CHARS = 500_000;

	private static final int MAX_ARCHIVE_ENTRY_COUNT = 10_000;

	private static final long MAX_ARCHIVE_ENTRY_BYTES = 60L * 1024 * 1024;

	private static final long MAX_ARCHIVE_EXPANDED_BYTES = 100L * 1024 * 1024;

	private static final int MAX_PDF_PAGES = 2_000;

	private static final long MAX_PDF_CONTENT_STREAM_BYTES = 64L * 1024 * 1024;

	private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("doc", "docx", "pdf", "txt", "md", "markdown");

	private static final Map<String, String> CONTENT_TYPES = Map.of("doc", "application/msword", "docx",
			"application/vnd.openxmlformats-officedocument.wordprocessingml.document", "pdf", "application/pdf",
			"txt", "text/plain", "md", "text/markdown", "markdown", "text/markdown");

	/**
	 * 校验并解析上传的招标文件。
	 * @param file 上传文件
	 * @return 解析结果
	 */
	public ParsedDocument parse(MultipartFile file) {
		if (file == null) {
			throw invalid("源文件不能为空");
		}
		String fileName = safeFileName(file.getOriginalFilename());
		String extension = validateMetadata(fileName, file.getSize());
		byte[] bytes;
		try (InputStream input = file.getInputStream()) {
			bytes = readBounded(input);
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (IOException exception) {
			throw invalid("源文件读取失败", exception);
		}

		validateFileFormat(bytes, extension);
		String content = validateContent(parseContent(bytes, extension));
		return new ParsedDocument(fileName, extension, CONTENT_TYPES.get(extension), bytes.length, sha256(bytes),
				content, content.length(), bytes);
	}

	/**
	 * 校验上传元数据并返回规范化扩展名。
	 * @param originalFilename 原始文件名
	 * @param declaredSize 声明的文件大小
	 * @return 小写扩展名
	 */
	public String validateMetadata(String originalFilename, long declaredSize) {
		String fileName = safeFileName(originalFilename);
		if (declaredSize < 0) {
			throw invalid("源文件大小无效");
		}
		if (declaredSize > MAX_FILE_BYTES) {
			throw invalid("源文件不能超过 50 MB");
		}
		int separator = fileName.lastIndexOf('.');
		if (separator <= 0 || separator == fileName.length() - 1) {
			throw invalid("源文件缺少有效扩展名");
		}
		String extension = fileName.substring(separator + 1).toLowerCase(Locale.ROOT);
		if (!SUPPORTED_EXTENSIONS.contains(extension)) {
			throw invalid("源文件仅支持 doc、docx、pdf、txt、md、markdown 格式");
		}
		return extension;
	}

	/**
	 * 校验解析后的正文。
	 * @param content 正文
	 * @return 原正文
	 */
	public String validateContent(String content) {
		if (StrUtil.isBlank(content)) {
			throw invalid("源文件正文不能为空");
		}
		if (content.length() > MAX_CONTENT_CHARS) {
			throw invalid("源文件正文不能超过 500000 个字符");
		}
		return content;
	}

	private byte[] readBounded(InputStream input) throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream(8192);
		byte[] buffer = new byte[8192];
		long total = 0;
		int read;
		while ((read = input.read(buffer)) != -1) {
			total += read;
			if (total > MAX_FILE_BYTES) {
				throw invalid("源文件实际内容不能超过 50 MB");
			}
			output.write(buffer, 0, read);
		}
		return output.toByteArray();
	}

	private String parseContent(byte[] bytes, String extension) {
		try {
			return switch (extension) {
				case "doc", "docx" ->
					new ApachePoiDocumentParser().parse(new ByteArrayInputStream(bytes)).text();
				case "pdf" -> new ApachePdfBoxDocumentParser().parse(new ByteArrayInputStream(bytes)).text();
				case "txt", "md", "markdown" -> parsePlainText(bytes);
				default -> throw invalid("源文件格式不受支持");
			};
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (RuntimeException exception) {
			throw invalid("源文件解析失败，请检查文件是否完整", exception);
		}
	}

	private void validateFileFormat(byte[] bytes, String extension) {
		switch (extension) {
			case "doc" -> validateLegacyWord(bytes);
			case "docx" -> validateOpenXmlWord(bytes);
			case "pdf" -> validatePdf(bytes);
			default -> {
				// 纯文本格式由严格 UTF-8 解码校验。
			}
		}
	}

	private void validateLegacyWord(byte[] bytes) {
		try (InputStream input = FileMagic.prepareToCheckMagic(new ByteArrayInputStream(bytes))) {
			if (FileMagic.valueOf(input) != FileMagic.OLE2) {
				throw formatMismatch();
			}
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (IOException exception) {
			throw formatMismatch(exception);
		}
		try (POIFSFileSystem fileSystem = new POIFSFileSystem(new ByteArrayInputStream(bytes))) {
			if (!fileSystem.getRoot().hasEntry("WordDocument")) {
				throw formatMismatch();
			}
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (IOException | RuntimeException exception) {
			throw formatMismatch(exception);
		}
	}

	private void validateOpenXmlWord(byte[] bytes) {
		boolean hasContentTypes = false;
		boolean hasWordDocument = false;
		int entries = 0;
		long expandedBytes = 0;
		byte[] buffer = new byte[8192];
		try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			ZipEntry entry;
			while ((entry = input.getNextEntry()) != null) {
				entries++;
				if (entries > MAX_ARCHIVE_ENTRY_COUNT) {
					throw invalid("Word 文档压缩条目数量超限");
				}
				String name = entry.getName();
				if (StrUtil.isBlank(name) || StrUtil.startWith(name, "/") || StrUtil.contains(name, "\\")
						|| StrUtil.contains(name, "../")) {
					throw formatMismatch();
				}
				if ("word/vbaProject.bin".equalsIgnoreCase(name)) {
					throw invalid("不支持包含宏的 Word 文档");
				}
				hasContentTypes |= "[Content_Types].xml".equals(name);
				hasWordDocument |= "word/document.xml".equals(name);
				long entryBytes = 0;
				int read;
				while ((read = input.read(buffer)) != -1) {
					entryBytes += read;
					expandedBytes += read;
					if (entryBytes > MAX_ARCHIVE_ENTRY_BYTES || expandedBytes > MAX_ARCHIVE_EXPANDED_BYTES) {
						throw invalid("Word 文档解压内容大小超限");
					}
				}
			}
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (IOException | RuntimeException exception) {
			throw formatMismatch(exception);
		}
		if (!hasContentTypes || !hasWordDocument) {
			throw formatMismatch();
		}
	}

	private void validatePdf(byte[] bytes) {
		if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F'
				|| bytes[4] != '-') {
			throw formatMismatch();
		}
		try (PDDocument document = Loader.loadPDF(bytes, StrUtil.EMPTY, null, null,
				IOUtils.createTempFileOnlyStreamCache())) {
			if (document.getNumberOfPages() > MAX_PDF_PAGES) {
				throw invalid("PDF 页数不能超过 " + MAX_PDF_PAGES + " 页");
			}
			long contentBytes = 0;
			Set<COSStream> visitedResourceStreams = Collections.newSetFromMap(new IdentityHashMap<>());
			for (PDPage page : document.getPages()) {
				if (page.hasContents()) {
					try (InputStream content = page.getContents()) {
						contentBytes = countPdfContentBytes(content, contentBytes);
					}
				}
				contentBytes = countPdfResourceBytes(page.getResources(), contentBytes, visitedResourceStreams);
			}
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (IOException | RuntimeException exception) {
			throw formatMismatch(exception);
		}
	}

	private long countPdfResourceBytes(PDResources resources, long initialBytes, Set<COSStream> visitedStreams)
			throws IOException {
		if (resources == null) {
			return initialBytes;
		}
		long total = initialBytes;
		for (COSName name : resources.getXObjectNames()) {
			PDXObject resource = resources.getXObject(name);
			if (resource == null || !visitedStreams.add(resource.getCOSObject())) {
				continue;
			}
			try (InputStream content = resource.getStream().createInputStream()) {
				total = countPdfContentBytes(content, total);
			}
			if (resource instanceof PDFormXObject form) {
				total = countPdfResourceBytes(form.getResources(), total, visitedStreams);
			}
		}
		return total;
	}

	private long countPdfContentBytes(InputStream input, long initialBytes) throws IOException {
		long total = initialBytes;
		byte[] buffer = new byte[8192];
		int read;
		while ((read = input.read(buffer)) != -1) {
			total += read;
			if (total > MAX_PDF_CONTENT_STREAM_BYTES) {
				throw invalid("PDF 解压内容大小超限");
			}
		}
		return total;
	}

	private String parsePlainText(byte[] bytes) {
		if (bytes.length > (long) MAX_CONTENT_CHARS * 3) {
			throw invalid("源文件正文不能超过 500000 个字符");
		}
		return decodeUtf8(bytes);
	}

	private String decodeUtf8(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(bytes))
				.toString();
		}
		catch (CharacterCodingException exception) {
			throw invalid("文本文件必须使用 UTF-8 编码", exception);
		}
	}

	private String safeFileName(String originalFilename) {
		if (StrUtil.isBlank(originalFilename)) {
			throw invalid("源文件名不能为空");
		}
		String normalized = originalFilename.replace('\\', '/');
		String fileName = StrUtil.trim(normalized.substring(normalized.lastIndexOf('/') + 1));
		if (StrUtil.isEmpty(fileName) || ".".equals(fileName) || "..".equals(fileName) || fileName.length() > 255
				|| fileName.chars().anyMatch(character -> Character.isISOControl(character))) {
			throw invalid("源文件名无效");
		}
		return fileName;
	}

	private String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("当前运行环境不支持 SHA-256", exception);
		}
	}

	private AiTenderBadRequestException invalid(String detail) {
		return new AiTenderBadRequestException(detail);
	}

	private AiTenderBadRequestException invalid(String detail, Throwable cause) {
		return new AiTenderBadRequestException(detail, cause);
	}

	private AiTenderBadRequestException formatMismatch() {
		return invalid("源文件格式与扩展名不匹配");
	}

	private AiTenderBadRequestException formatMismatch(Throwable cause) {
		return invalid("源文件格式与扩展名不匹配", cause);
	}

	/**
	 * 已解析且保留原始字节的源文档。
	 *
	 * @param fileName 文件名
	 * @param extension 文件扩展名
	 * @param contentType 文件内容类型
	 * @param size 文件大小
	 * @param sha256 文件哈希值
	 * @param content 解析正文
	 * @param contentLength 解析正文长度
	 * @param bytes 原始文件字节
	 */
	public record ParsedDocument(String fileName, String extension, String contentType, long size, String sha256,
			String content, int contentLength, byte[] bytes) {

		public ParsedDocument {
			bytes = bytes.clone();
		}

		/**
		 * 返回原始文件字节的副本。
		 * @return 文件字节副本
		 */
		@Override
		public byte[] bytes() {
			return bytes.clone();
		}

	}

}
