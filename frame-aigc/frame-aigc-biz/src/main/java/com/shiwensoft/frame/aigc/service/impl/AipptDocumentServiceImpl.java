package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.dto.AipptOnlyOfficeCallbackDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.mapper.AipptProjectMapper;
import com.shiwensoft.frame.aigc.service.AipptDocumentService;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.support.aippt.AipptAccessContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentContent;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeCoverGenerator;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeForceSaveService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPptxValidator;
import com.shiwensoft.frame.aigc.vo.AipptOnlyOfficeCallbackResultVO;
import com.shiwensoft.frame.aigc.vo.AipptOnlyOfficeEditorConfigVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AipptDocumentServiceImpl implements AipptDocumentService {
	private static final int CALLBACK_SUCCESS = 0;

	private static final int CALLBACK_FAILURE = 1;

	private static final int STATUS_EDITING = 1;

	private static final int STATUS_READY_FOR_SAVE = 2;

	private static final int STATUS_SAVE_ERROR = 3;

	private static final int STATUS_CLOSED_WITHOUT_CHANGES = 4;

	private static final int STATUS_FORCE_SAVE = 6;

	private static final int STATUS_FORCE_SAVE_ERROR = 7;

	private static final int COMMAND_FORCE_SAVE_TYPE = 0;

	private final AipptProjectService projectService;
	private final AipptProjectMapper projectMapper;
	private final AipptAccessContext accessContext;
	private final AipptDocumentFileStore fileStore;
	private final AipptPptxValidator pptxValidator;
	private final AipptOnlyOfficeCoverGenerator coverGenerator;
	private final AipptOnlyOfficeForceSaveService forceSaveService;
	private final AipptOnlyOfficeProperties properties;

	@Override
	@Transactional(rollbackFor = Exception.class)
	public AipptProjectVO register(Long projectId, Integer projectVersion, MultipartFile file) {
		AipptProjectVO project = projectService.get(projectId);
		if (project.getStatus() != AipptProjectStatusEnum.DRAFT || StrUtil.isBlank(project.getSlidesContent())) {
			throw new AipptStateConflictException("项目尚未生成可注册的幻灯片快照");
		}
		if (!Objects.equals(project.getProjectVersion(), projectVersion)) {
			throw new AipptStateConflictException("项目版本已变化，请重新生成 PPTX");
		}
		byte[] bytes;
		try {
			bytes = file == null ? null : file.getBytes();
		}
		catch (IOException exception) {
			throw new AipptBadRequestException("PPTX 文件读取失败");
		}
		String filename = file == null ? null : file.getOriginalFilename();
		pptxValidator.validate(filename, bytes);
		String key = newKey();
		String url = fileStore.upload(projectId, key, bytes);
		String coverUrl = generateCover(projectId, key, url);
		int affected = projectMapper.registerDocument(projectId, accessContext.tenantId(), projectVersion, url, key, coverUrl,
				accessContext.username());
		if (affected == 0) {
			throw new AipptStateConflictException("项目版本已变化，请重新注册 PPTX");
		}
		return projectService.get(projectId);
	}

	@Override
	public AipptProjectVO refreshCover(Long projectId) {
		AipptProjectVO project = projectService.get(projectId);
		if (project.getStatus() != AipptProjectStatusEnum.EDITABLE || StrUtil.isBlank(project.getDocumentUrl())
				|| StrUtil.isBlank(project.getDocumentKey())) {
			throw new AipptStateConflictException("项目尚未生成可设置封面的 PPTX");
		}
		forceSaveService.forceSaveAndWait(project.getDocumentKey());
		AipptProjectVO latest = projectService.get(projectId);
		if (latest.getStatus() != AipptProjectStatusEnum.EDITABLE || StrUtil.isBlank(latest.getDocumentUrl())
				|| StrUtil.isBlank(latest.getDocumentKey())) {
			throw new AipptStateConflictException("项目文档已变化，请重新设置封面");
		}
		String coverUrl = coverGenerator.generate(projectId, latest.getDocumentKey(), latest.getDocumentUrl());
		int affected = projectMapper.updateCover(projectId, accessContext.tenantId(), latest.getDocumentKey(), coverUrl,
				accessContext.username());
		if (affected == 0) {
			throw new AipptStateConflictException("项目文档已变化，请重新设置封面");
		}
		return projectService.get(projectId);
	}

	@Override
	public AipptDocumentContent download(Long projectId) {
		AipptProjectVO project = projectService.get(projectId);
		return content(project.getTitle(), project.getDocumentUrl());
	}

	@Override
	public AipptDocumentContent publicDownload(String key) {
		AipptProjectEntity project = projectMapper.selectByDocumentKey(key);
		if (project == null || !Objects.equals(project.getDocumentKey(), key)) {
			throw new AipptNotFoundException("文档不存在");
		}
		return content(project.getTitle(), project.getDocumentUrl());
	}

	@Override
	public AipptOnlyOfficeEditorConfigVO editorConfig(Long projectId, boolean editable) {
		AipptProjectVO project = projectService.get(projectId);
		if (project.getStatus() != AipptProjectStatusEnum.EDITABLE || StrUtil.isBlank(project.getDocumentKey())) {
			throw new AipptStateConflictException("项目尚未注册为可编辑文档");
		}
		String publicBase = trimSlash(properties.getPigApiUrl());
		Map<String, Object> document = new LinkedHashMap<>();
		document.put("fileType", "pptx");
		document.put("key", project.getDocumentKey());
		document.put("title", safeFilename(project.getTitle()));
		document.put("url", publicBase + "/aippt/onlyoffice/document/" + project.getDocumentKey());
		document.put("permissions", Map.of("edit", editable, "download", true, "print", true));
		Map<String, Object> editorConfig = new LinkedHashMap<>();
		editorConfig.put("callbackUrl", publicBase + "/aippt/onlyoffice/callback/" + projectId);
		editorConfig.put("lang", "zh-CN");
		editorConfig.put("mode", editable ? "edit" : "view");
		editorConfig.put("user", Map.of("id", String.valueOf(accessContext.userId()), "name", accessContext.username()));
		Map<String, Object> config = new LinkedHashMap<>();
		config.put("documentType", "slide");
		config.put("document", document);
		config.put("editorConfig", editorConfig);
		return new AipptOnlyOfficeEditorConfigVO(trimSlash(properties.getUrl()), config);
	}

	@Override
	public AipptOnlyOfficeCallbackResultVO callback(Long projectId, AipptOnlyOfficeCallbackDTO callback) {
		if (callback == null || callback.getStatus() == null) {
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_FAILURE);
		}
		if (callback.getStatus() == STATUS_EDITING || callback.getStatus() == STATUS_CLOSED_WITHOUT_CHANGES) {
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
		}
		if (callback.getStatus() == STATUS_SAVE_ERROR || callback.getStatus() == STATUS_FORCE_SAVE_ERROR) {
			if (isCommandForceSave(callback)) {
				forceSaveService.fail(callback.getKey());
			}
			log.warn("ONLYOFFICE 编辑异常 projectId={}, status={}, error={}", projectId, callback.getStatus(), callback.getError());
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
		}
		if (callback.getStatus() != STATUS_READY_FOR_SAVE && callback.getStatus() != STATUS_FORCE_SAVE) {
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
		}
		try {
			AipptProjectEntity current = projectMapper.selectByDocumentKey(callback.getKey());
			if (current == null || !Objects.equals(current.getId(), projectId)) {
				if (isCommandForceSave(callback)) {
					forceSaveService.fail(callback.getKey());
				}
				log.warn("忽略过期 ONLYOFFICE 回调 projectId={}, documentKey={}, status={}", projectId, callback.getKey(),
						callback.getStatus());
				return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
			}
			byte[] bytes = downloadFromDocumentServer(callback.getUrl());
			pptxValidator.validate("callback.pptx", bytes);
			String newKey = callback.getStatus() == STATUS_READY_FOR_SAVE ? newKey() : current.getDocumentKey();
			String newUrl = fileStore.upload(projectId, newKey, bytes);
			int affected = projectMapper.updateDocumentFromCallback(projectId, current.getDocumentKey(), newUrl, newKey,
					current.getCoverUrl());
			if (affected != 1) {
				if (isCommandForceSave(callback)) {
					forceSaveService.fail(callback.getKey());
				}
				log.warn("忽略保存期间已过期的 ONLYOFFICE 回调 projectId={}, documentKey={}, status={}", projectId,
						callback.getKey(), callback.getStatus());
				return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
			}
			if (isCommandForceSave(callback)) {
				forceSaveService.complete(callback.getKey());
			}
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_SUCCESS);
		}
		catch (RuntimeException exception) {
			if (isCommandForceSave(callback)) {
				forceSaveService.fail(callback.getKey());
			}
			log.error("ONLYOFFICE 文档保存失败 projectId={}", projectId, exception);
			return new AipptOnlyOfficeCallbackResultVO(CALLBACK_FAILURE);
		}
	}

	private boolean isCommandForceSave(AipptOnlyOfficeCallbackDTO callback) {
		return (callback.getStatus() == STATUS_FORCE_SAVE || callback.getStatus() == STATUS_FORCE_SAVE_ERROR)
				&& Objects.equals(callback.getForceSaveType(), COMMAND_FORCE_SAVE_TYPE);
	}

	private String generateCover(Long projectId, String documentKey, String documentUrl) {
		try {
			return coverGenerator.generate(projectId, documentKey, documentUrl);
		}
		catch (RuntimeException exception) {
			log.warn("ONLYOFFICE 封面生成失败 projectId={}, documentKey={}", projectId, documentKey, exception);
			return null;
		}
	}

	private byte[] downloadFromDocumentServer(String url) {
		URI uri;
		try {
			uri = URI.create(url);
		}
		catch (RuntimeException exception) {
			throw new AipptBadRequestException("ONLYOFFICE 回调地址无效");
		}
		if (!sameOrigin(URI.create(properties.getUrl()), uri)) {
			throw new AipptBadRequestException("ONLYOFFICE 回调地址来源不可信");
		}
		HttpClient client = HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build();
		HttpRequest request = HttpRequest.newBuilder(uri).timeout(properties.getDownloadTimeout()).GET().build();
		try {
			HttpResponse<java.io.InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new AipptDataException("ONLYOFFICE 文件下载失败");
			}
			try (var input = response.body()) {
				return fileStore.readBounded(input);
			}
		}
		catch (IOException exception) {
			throw new AipptDataException("ONLYOFFICE 文件下载失败", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AipptDataException("ONLYOFFICE 文件下载被中断", exception);
		}
	}

	private AipptDocumentContent content(String title, String url) {
		if (StrUtil.isBlank(url)) {
			throw new AipptNotFoundException("PPTX 文档不存在");
		}
		return new AipptDocumentContent(fileStore.read(url), safeFilename(title), AipptConstants.PPTX_CONTENT_TYPE);
	}

	private boolean sameOrigin(URI expected, URI actual) {
		return Objects.equals(expected.getScheme(), actual.getScheme()) && Objects.equals(expected.getHost(), actual.getHost())
				&& effectivePort(expected) == effectivePort(actual);
	}

	private int effectivePort(URI uri) {
		return uri.getPort() >= 0 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
	}

	private String newKey() {
		return UUID.randomUUID().toString().replace(StrUtil.DASHED, StrUtil.EMPTY);
	}

	private String trimSlash(String value) {
		return StrUtil.removeSuffix(StrUtil.trim(value), StrUtil.SLASH);
	}

	private String safeFilename(String title) {
		return StrUtil.blankToDefault(title, "AI演示文稿").replaceAll("[\\\\/:*?\"<>|]", "_") + ".pptx";
	}
}
