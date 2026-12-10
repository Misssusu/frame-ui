package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.dto.AipptOnlyOfficeCallbackDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.mapper.AipptProjectMapper;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.support.aippt.AipptAccessContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeCoverGenerator;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeForceSaveService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPptxValidator;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptDocumentServiceImplTests {

	@Mock
	private AipptProjectService projectService;

	@Mock
	private AipptProjectMapper projectMapper;

	@Mock
	private AipptAccessContext accessContext;

	@Mock
	private AipptDocumentFileStore fileStore;

	@Mock
	private AipptPptxValidator pptxValidator;

	@Mock
	private AipptOnlyOfficeCoverGenerator coverGenerator;

	@Mock
	private AipptOnlyOfficeForceSaveService forceSaveService;

	private AipptDocumentServiceImpl service;
	private AipptOnlyOfficeProperties properties;

	@BeforeEach
	void setUp() {
		properties = new AipptOnlyOfficeProperties();
		service = new AipptDocumentServiceImpl(projectService, projectMapper, accessContext, fileStore, pptxValidator,
				coverGenerator, forceSaveService, properties);
	}

	@Test
	void registersGeneratedSnapshotAsEditableDocument() {
		AipptProjectVO draft = project(10L, AipptProjectStatusEnum.DRAFT, 3, null, null);
		AipptProjectVO editable = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/deck.pptx", "doc-key");
		when(projectService.get(10L)).thenReturn(draft, editable);
		when(accessContext.tenantId()).thenReturn(1L);
		when(accessContext.username()).thenReturn("tester");
		when(fileStore.upload(eq(10L), anyString(), any())).thenReturn("/files/deck.pptx");
		when(coverGenerator.generate(eq(10L), anyString(), eq("/files/deck.pptx"))).thenReturn("/files/cover.jpg");
		when(projectMapper.registerDocument(eq(10L), eq(1L), eq(3), eq("/files/deck.pptx"), anyString(),
				eq("/files/cover.jpg"), eq("tester")))
			.thenReturn(1);

		AipptProjectVO result = service.register(10L, 3,
				new MockMultipartFile("file", "deck.pptx", "application/octet-stream", new byte[] { 1, 2, 3 }));

		assertThat(result.getStatus()).isEqualTo(AipptProjectStatusEnum.EDITABLE);
		verify(pptxValidator).validate(eq("deck.pptx"), any());
	}

	@Test
	void keepsRegistrationSuccessfulWhenCoverGenerationFails() {
		AipptProjectVO draft = project(10L, AipptProjectStatusEnum.DRAFT, 3, null, null);
		AipptProjectVO editable = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/deck.pptx", "doc-key");
		when(projectService.get(10L)).thenReturn(draft, editable);
		when(accessContext.tenantId()).thenReturn(1L);
		when(accessContext.username()).thenReturn("tester");
		when(fileStore.upload(eq(10L), anyString(), any())).thenReturn("/files/deck.pptx");
		when(coverGenerator.generate(eq(10L), anyString(), eq("/files/deck.pptx")))
			.thenThrow(new IllegalStateException("converter unavailable"));
		when(projectMapper.registerDocument(eq(10L), eq(1L), eq(3), eq("/files/deck.pptx"), anyString(),
				eq(null), eq("tester")))
			.thenReturn(1);

		AipptProjectVO result = service.register(10L, 3,
				new MockMultipartFile("file", "deck.pptx", "application/octet-stream", new byte[] { 1, 2, 3 }));

		assertThat(result.getStatus()).isEqualTo(AipptProjectStatusEnum.EDITABLE);
	}

	@Test
	void refreshesCoverFromCurrentEditableDocumentWhenForceSaveHasNoChanges() {
		AipptProjectVO editable = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/deck.pptx", "doc-key");
		AipptProjectVO refreshed = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/deck.pptx", "doc-key");
		refreshed.setCoverUrl("/files/new-cover.jpg");
		when(projectService.get(10L)).thenReturn(editable, refreshed);
		when(accessContext.tenantId()).thenReturn(1L);
		when(accessContext.username()).thenReturn("tester");
		when(coverGenerator.generate(10L, "doc-key", "/files/deck.pptx")).thenReturn("/files/new-cover.jpg");
		when(projectMapper.updateCover(10L, 1L, "doc-key", "/files/new-cover.jpg", "tester")).thenReturn(1);
		when(forceSaveService.forceSaveAndWait("doc-key"))
			.thenReturn(AipptOnlyOfficeForceSaveService.Result.UNCHANGED);

		AipptProjectVO result = service.refreshCover(10L);

		assertThat(result.getCoverUrl()).isEqualTo("/files/new-cover.jpg");
		verify(coverGenerator).generate(10L, "doc-key", "/files/deck.pptx");
	}

	@Test
	void returnsCoverGeneratedFromForceSavedDocument() {
		AipptProjectVO editable = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/old.pptx", "doc-key");
		AipptProjectVO forceSaved = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/new.pptx", "doc-key");
		AipptProjectVO refreshed = project(10L, AipptProjectStatusEnum.EDITABLE, 4, "/files/new.pptx", "doc-key");
		refreshed.setCoverUrl("/files/new-cover.jpg");
		when(projectService.get(10L)).thenReturn(editable, forceSaved, refreshed);
		when(forceSaveService.forceSaveAndWait("doc-key"))
			.thenReturn(AipptOnlyOfficeForceSaveService.Result.UPDATED);
		when(coverGenerator.generate(10L, "doc-key", "/files/new.pptx")).thenReturn("/files/new-cover.jpg");
		when(accessContext.tenantId()).thenReturn(1L);
		when(accessContext.username()).thenReturn("tester");
		when(projectMapper.updateCover(10L, 1L, "doc-key", "/files/new-cover.jpg", "tester")).thenReturn(1);

		AipptProjectVO result = service.refreshCover(10L);

		assertThat(result.getDocumentUrl()).isEqualTo("/files/new.pptx");
		assertThat(result.getCoverUrl()).isEqualTo("/files/new-cover.jpg");
		verify(coverGenerator).generate(10L, "doc-key", "/files/new.pptx");
	}

	@Test
	void rejectsCoverRefreshWithoutEditableDocument() {
		when(projectService.get(10L)).thenReturn(project(10L, AipptProjectStatusEnum.DRAFT, 3, null, null));

		assertThatThrownBy(() -> service.refreshCover(10L))
			.isInstanceOf(AipptStateConflictException.class)
			.hasMessage("项目尚未生成可设置封面的 PPTX");
	}

	@Test
	void buildsBackendOwnedEditorConfiguration() {
		when(projectService.get(10L)).thenReturn(project(10L, AipptProjectStatusEnum.EDITABLE, 4,
				"/files/deck.pptx", "doc-key"));
		when(accessContext.userId()).thenReturn(2L);
		when(accessContext.username()).thenReturn("tester");

		var result = service.editorConfig(10L, true);
		Map<?, ?> document = (Map<?, ?>) result.config().get("document");
		Map<?, ?> editor = (Map<?, ?>) result.config().get("editorConfig");

		assertThat(result.documentServerUrl()).isEqualTo("http://localhost:8082");
		assertThat(document.get("url")).isEqualTo("http://host.docker.internal:9999/admin/aippt/onlyoffice/document/doc-key");
		assertThat(editor.get("callbackUrl")).isEqualTo("http://host.docker.internal:9999/admin/aippt/onlyoffice/callback/10");
		assertThat(editor.get("mode")).isEqualTo("edit");
	}

	@Test
	void buildsReadOnlyConfigurationWithoutEditPermission() {
		when(projectService.get(10L)).thenReturn(project(10L, AipptProjectStatusEnum.EDITABLE, 4,
				"/files/deck.pptx", "doc-key"));
		when(accessContext.userId()).thenReturn(2L);
		when(accessContext.username()).thenReturn("tester");

		var result = service.editorConfig(10L, false);
		Map<?, ?> document = (Map<?, ?>) result.config().get("document");
		Map<?, ?> permissions = (Map<?, ?>) document.get("permissions");
		Map<?, ?> editor = (Map<?, ?>) result.config().get("editorConfig");

		assertThat(permissions.get("edit")).isEqualTo(false);
		assertThat(editor.get("mode")).isEqualTo("view");
	}

	@Test
	void acknowledgesNonSaveCallbackStatuses() {
		AipptOnlyOfficeCallbackDTO callback = new AipptOnlyOfficeCallbackDTO();
		callback.setStatus(1);

		assertThat(service.callback(10L, callback).error()).isZero();
	}

	@Test
	void acknowledgesExpiredCallbackAndFailsPendingForceSave() {
		AipptOnlyOfficeCallbackDTO callback = new AipptOnlyOfficeCallbackDTO();
		callback.setStatus(6);
		callback.setForceSaveType(0);
		callback.setKey("missing-key");

		assertThat(service.callback(10L, callback).error()).isZero();
		verify(forceSaveService).fail("missing-key");
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 6 })
	void preservesCurrentCoverWhenOnlyOfficeSavesDocument(int callbackStatus) throws Exception {
		byte[] pptx = new byte[] { 1, 2, 3 };
		HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
		server.createContext("/saved.pptx", exchange -> {
			exchange.sendResponseHeaders(200, pptx.length);
			exchange.getResponseBody().write(pptx);
			exchange.close();
		});
		server.start();
		try {
			String serverUrl = "http://localhost:" + server.getAddress().getPort();
			properties.setUrl(serverUrl);
			AipptProjectEntity current = new AipptProjectEntity();
			current.setId(10L);
			current.setDocumentKey("old-key");
			current.setCoverUrl("/files/old-cover.jpg");
			when(projectMapper.selectByDocumentKey("old-key")).thenReturn(current);
			when(fileStore.readBounded(any())).thenReturn(pptx);
			when(fileStore.upload(eq(10L), anyString(), eq(pptx))).thenReturn("/files/new.pptx");
			when(projectMapper.updateDocumentFromCallback(eq(10L), eq("old-key"), eq("/files/new.pptx"), anyString(),
					eq("/files/old-cover.jpg")))
				.thenReturn(1);
			AipptOnlyOfficeCallbackDTO callback = new AipptOnlyOfficeCallbackDTO();
			callback.setStatus(callbackStatus);
			callback.setKey("old-key");
			callback.setUrl(serverUrl + "/saved.pptx");
			if (callbackStatus == 6) {
				callback.setForceSaveType(1);
			}

			assertThat(service.callback(10L, callback).error()).isZero();
			verifyNoInteractions(coverGenerator);
			verify(forceSaveService, never()).complete("old-key");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void completesPendingWaiterForCommandForceSaveCallback() throws Exception {
		byte[] pptx = new byte[] { 1, 2, 3 };
		HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
		server.createContext("/saved.pptx", exchange -> {
			exchange.sendResponseHeaders(200, pptx.length);
			exchange.getResponseBody().write(pptx);
			exchange.close();
		});
		server.start();
		try {
			String serverUrl = "http://localhost:" + server.getAddress().getPort();
			properties.setUrl(serverUrl);
			AipptProjectEntity current = new AipptProjectEntity();
			current.setId(10L);
			current.setDocumentKey("old-key");
			current.setCoverUrl("/files/old-cover.jpg");
			when(projectMapper.selectByDocumentKey("old-key")).thenReturn(current);
			when(fileStore.readBounded(any())).thenReturn(pptx);
			when(fileStore.upload(10L, "old-key", pptx)).thenReturn("/files/new.pptx");
			when(projectMapper.updateDocumentFromCallback(10L, "old-key", "/files/new.pptx", "old-key",
					"/files/old-cover.jpg"))
				.thenReturn(1);
			AipptOnlyOfficeCallbackDTO callback = new AipptOnlyOfficeCallbackDTO();
			callback.setStatus(6);
			callback.setForceSaveType(0);
			callback.setKey("old-key");
			callback.setUrl(serverUrl + "/saved.pptx");

			assertThat(service.callback(10L, callback).error()).isZero();
			verify(forceSaveService).complete("old-key");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void acknowledgesCallbackThatBecomesExpiredDuringSave() throws Exception {
		byte[] pptx = new byte[] { 1, 2, 3 };
		HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
		server.createContext("/saved.pptx", exchange -> {
			exchange.sendResponseHeaders(200, pptx.length);
			exchange.getResponseBody().write(pptx);
			exchange.close();
		});
		server.start();
		try {
			String serverUrl = "http://localhost:" + server.getAddress().getPort();
			properties.setUrl(serverUrl);
			AipptProjectEntity current = new AipptProjectEntity();
			current.setId(10L);
			current.setDocumentKey("old-key");
			current.setCoverUrl("/files/old-cover.jpg");
			when(projectMapper.selectByDocumentKey("old-key")).thenReturn(current);
			when(fileStore.readBounded(any())).thenReturn(pptx);
			when(fileStore.upload(10L, "old-key", pptx)).thenReturn("/files/new.pptx");
			when(projectMapper.updateDocumentFromCallback(10L, "old-key", "/files/new.pptx", "old-key",
					"/files/old-cover.jpg"))
				.thenReturn(0);
			AipptOnlyOfficeCallbackDTO callback = new AipptOnlyOfficeCallbackDTO();
			callback.setStatus(6);
			callback.setForceSaveType(1);
			callback.setKey("old-key");
			callback.setUrl(serverUrl + "/saved.pptx");

			assertThat(service.callback(10L, callback).error()).isZero();
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void rejectsPublicDownloadWhenKeyDoesNotMatchStoredDocument() {
		AipptProjectEntity entity = new AipptProjectEntity();
		entity.setDocumentKey("other-key");
		when(projectMapper.selectByDocumentKey("doc-key")).thenReturn(entity);

		assertThatThrownBy(() -> service.publicDownload("doc-key")).isInstanceOf(AipptNotFoundException.class);
	}

	private AipptProjectVO project(Long id, AipptProjectStatusEnum status, int version, String url, String key) {
		AipptProjectVO project = new AipptProjectVO();
		project.setId(id);
		project.setTitle("季度复盘");
		project.setStatus(status);
		project.setProjectVersion(version);
		project.setSlidesContent("[{}]");
		project.setDocumentUrl(url);
		project.setDocumentKey(key);
		return project;
	}
}
