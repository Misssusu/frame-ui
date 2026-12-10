package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.dto.AipptRequirementFileParseDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.service.AipptRequirementFileService;
import com.shiwensoft.frame.aigc.support.handler.parse.OfficeUploadFileParseHandler;
import com.shiwensoft.frame.aigc.support.handler.parse.TextUploadFileParseHandler;
import com.shiwensoft.frame.aigc.vo.AipptRequirementFileVO;
import feign.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AipptRequirementFileServiceImpl implements AipptRequirementFileService {

	private static final int MAX_CONTENT_LENGTH = 50_000;

	private static final Set<String> OFFICE_EXTENSIONS = Set.of("doc", "docx");

	private static final Set<String> TEXT_EXTENSIONS = Set.of("txt", "md", "markdown");

	private final RemoteFileService remoteFileService;

	private final OfficeUploadFileParseHandler officeParser;

	private final TextUploadFileParseHandler textParser;

	@Override
	public AipptRequirementFileVO parse(AipptRequirementFileParseDTO dto) {
		String extension = FileUtil.extName(dto.getFileName()).toLowerCase(Locale.ROOT);
		if (!OFFICE_EXTENSIONS.contains(extension) && !TEXT_EXTENSIONS.contains(extension)) {
			throw new AipptBadRequestException("仅支持 doc、docx、txt、md、markdown 文件");
		}
		AiDocumentEntity document = new AiDocumentEntity();
		document.setName(dto.getFileName());
		document.setFileUrl(dto.getFileUrl());
		try (Response response = remoteFileService.getFile(dto.getFileUrl());
				InputStream inputStream = response.body().asInputStream()) {
			Pair<FileParserStatusEnums, String> result = OFFICE_EXTENSIONS.contains(extension)
					? officeParser.file2String(document, inputStream, extension)
					: textParser.file2String(document, inputStream, extension);
			if (result.getKey() != FileParserStatusEnums.PARSE_SUCCESS) {
				throw new AipptBadRequestException("文件解析失败");
			}
			String content = StrUtil.trim(result.getValue());
			if (content.length() > MAX_CONTENT_LENGTH) {
				throw new AipptBadRequestException("文件内容超过50000个字符，请精简后重新上传");
			}
			return new AipptRequirementFileVO(dto.getFileName(), dto.getFileUrl(), content, content.length());
		}
		catch (IOException | RuntimeException exception) {
			if (exception instanceof AipptBadRequestException badRequestException) throw badRequestException;
			throw new AipptBadRequestException("文件解析失败");
		}
	}

}
