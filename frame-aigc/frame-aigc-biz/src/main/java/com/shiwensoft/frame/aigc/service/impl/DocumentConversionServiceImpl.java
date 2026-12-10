package com.shiwensoft.frame.aigc.service.impl;

import com.aspose.words.ConvertUtil;
import com.aspose.words.CssStyleSheetType;
import com.aspose.words.Document;
import com.aspose.words.FontSettings;
import com.aspose.words.HtmlLoadOptions;
import com.aspose.words.HtmlSaveOptions;
import com.aspose.words.LoadFormat;
import com.aspose.words.PageSetup;
import com.aspose.words.PaperSize;
import com.aspose.words.SaveFormat;
import com.aspose.words.Section;
import com.shiwensoft.frame.aigc.service.DocumentConversionService;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 基于 Aspose.Words 的文档转换实现。
 */
@Service
public class DocumentConversionServiceImpl implements DocumentConversionService {

	static {
		FontSettings.getDefaultInstance().setFontsFolders(
				new String[] { "/usr/share/fonts", "/System/Library/Fonts", "/Library/Fonts", "/opt/fonts" }, true);
	}

	@Override
	public byte[] htmlToDocx(byte[] htmlBytes, String baseUrl) {
		try {
			HtmlLoadOptions loadOptions = new HtmlLoadOptions();
			loadOptions.setLoadFormat(LoadFormat.HTML);
			loadOptions.setEncoding(StandardCharsets.UTF_8);
			if (StringUtils.hasText(baseUrl)) {
				loadOptions.setBaseUri(baseUrl);
			}
			try (ByteArrayInputStream input = new ByteArrayInputStream(htmlBytes);
					ByteArrayOutputStream output = new ByteArrayOutputStream()) {
				Document document = new Document(input, loadOptions);
				for (Section section : document.getSections()) {
					PageSetup pageSetup = section.getPageSetup();
					pageSetup.setPaperSize(PaperSize.A4);
					pageSetup.setTopMargin(ConvertUtil.millimeterToPoint(20));
					pageSetup.setBottomMargin(ConvertUtil.millimeterToPoint(20));
					pageSetup.setLeftMargin(ConvertUtil.millimeterToPoint(25));
					pageSetup.setRightMargin(ConvertUtil.millimeterToPoint(25));
				}
				document.save(output, SaveFormat.DOCX);
				return output.toByteArray();
			}
		}
		catch (Exception exception) {
			throw new CheckedException("HTML 转 DOCX 失败");
		}
	}

	@Override
	public String wordToHtml(InputStream inputStream) {
		try {
			Document document = new Document(inputStream);
			HtmlSaveOptions options = new HtmlSaveOptions(SaveFormat.HTML);
			options.setEncoding(StandardCharsets.UTF_8);
			options.setPrettyFormat(true);
			options.setExportImagesAsBase64(true);
			options.setCssStyleSheetType(CssStyleSheetType.INLINE);
			options.setExportRoundtripInformation(false);
			try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
				document.save(output, options);
				String fullHtml = output.toString(StandardCharsets.UTF_8);
				return Jsoup.parse(fullHtml).body().html();
			}
		}
		catch (Exception exception) {
			throw new CheckedException("Word 转 HTML 失败");
		}
	}
}
