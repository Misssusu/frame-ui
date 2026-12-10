package com.shiwensoft.frame.aigc.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.controller.AiDocumentController;
import com.shiwensoft.frame.aigc.dto.AiCrawleDocumentDTO;
import com.shiwensoft.frame.aigc.dto.JinaReadAndFetchContentResponse;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import com.shiwensoft.frame.admin.api.feign.RemoteRoleService;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO.VisibleUser;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentRoleMapper;
import java.util.ArrayList;
import java.util.Collection;
import static org.mockito.Mockito.*;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.service.AiJinaReaderAssistantService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentProcessService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.provider.TagClassifierProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiDocumentServiceImpl} 文档角色契约与级联删除单元测试。
 *
 * @author frame
 * @date 2026-08-10
 */
@ExtendWith(MockitoExtension.class)
class AiDocumentServiceImplTests {

	@Mock
	private AiDocumentMapper documentMapper;

	@Mock
	private AiJinaReaderAssistantService readerAssistantService;

	@Mock
	private DocumentProcessService documentProcessService;

	@Mock
	private AiKnowledgeProperties knowledgeProperties;

	@Mock
	private AiDatasetMapper datasetMapper;

	@Mock
	private AiSliceService sliceService;

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private AiModelService modelService;

	@Mock
	private RemoteFileService remoteFileService;

	@Mock
	private TagClassifierProvider classifierProvider;

	@Mock
	private AiDocumentRoleService documentRoleService;

	@InjectMocks
	private AiDocumentServiceImpl service;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(service, "baseMapper", documentMapper);
	}

	@Test
	void crawlFailureDoesNotBecomeDocumentContent() throws Exception {
		AiModelEntity model = new AiModelEntity();
		model.setApiKey("test-key");
		when(modelService.listEnabledModels(any())).thenReturn(List.of(parseModel(ModelSupportEnums.JINA_READER)));
		when(modelProvider.getByModelName(ModelSupportEnums.JINA_READER.getCode())).thenReturn(model);
		when(readerAssistantService.readAndFetchContent(anyString(), anyMap()))
			.thenThrow(new IllegalStateException("upstream private detail"));
		AiCrawleDocumentDTO request = new AiCrawleDocumentDTO();
		request.setUrl("https://example.com/article");
		var result = new AiDocumentController(documentProcessService, service, null).crawleDocument(request);
		assertThat(result.getCode()).isEqualTo(1);
		assertThat(result.getData()).isNull();
		assertThat(result.getMsg()).contains("Jina").doesNotContain("upstream private detail");

		clearInvocations(modelProvider, readerAssistantService);
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/tools/fetch", exchange -> {
			exchange.sendResponseHeaders(401, -1);
			exchange.close();
		});
		server.start();
		try {
			AiModelEntity fetch = new AiModelEntity();
			fetch.setProvider("DeepSeek");
			fetch.setEnabled(YesNoEnum.YES.getCode());
			fetch.setApiKey("invalid-key");
			fetch.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
			when(modelService.getByModelName(ModelSupportEnums.DEEPSEEK_FETCH.getCode())).thenReturn(fetch);
			when(modelService.listEnabledModels(any())).thenReturn(List.of(parseModel(ModelSupportEnums.DEEPSEEK_FETCH)));
			var failure = new AiDocumentController(documentProcessService, service, null).crawleDocument(request);
			assertThat(failure.getCode()).isEqualTo(1);
			assertThat(failure.getData()).isNull();
			assertThat(failure.getMsg()).contains("HTTP 401", "API Key 无效").doesNotContain("invalid-key");
			verifyNoInteractions(modelProvider, readerAssistantService);
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void fetchesByEnabledParseModel() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicReference<String> authorization = new AtomicReference<>();
		AtomicReference<String> requestBody = new AtomicReference<>();
		AtomicReference<String> method = new AtomicReference<>();
		server.createContext("/v1/tools/fetch", exchange -> {
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			method.set(exchange.getRequestMethod());
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] body = "{\"title\":\"网页标题\",\"content\":\"# Markdown 正文\"}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		try {
			AiModelEntity model = new AiModelEntity();
			model.setProvider("DeepSeek");
			model.setEnabled(YesNoEnum.YES.getCode());
			model.setApiKey("fetch-key");
			model.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
			when(modelService.getByModelName(ModelSupportEnums.DEEPSEEK_FETCH.getCode())).thenReturn(model);
			AiCrawleDocumentDTO request = new AiCrawleDocumentDTO();
			when(modelService.listEnabledModels(any())).thenReturn(List.of(parseModel(ModelSupportEnums.KNOWHERE), parseModel(ModelSupportEnums.DEEPSEEK_FETCH)));
			request.setUrl("https://example.com/article");
			var controller = new AiDocumentController(documentProcessService, service, null);
			var result = controller.crawleDocument(request);
			assertThat(result.getCode()).isZero();
			assertThat(result.getData()).isEqualTo("# Markdown 正文");
			assertThat(method.get()).isEqualTo("POST");
			assertThat(authorization.get()).isEqualTo("Bearer fetch-key");
			assertThat(new ObjectMapper().readTree(requestBody.get()))
				.isEqualTo(new ObjectMapper().readTree("{\"url\":\"https://example.com/article\"}"));
			verifyNoInteractions(modelProvider, readerAssistantService);
			verify(modelService).getByModelName("deepseek-web-fetch");

			AiModelEntity jina = new AiModelEntity();
			jina.setApiKey("jina-key");
			when(modelProvider.getByModelName(ModelSupportEnums.JINA_READER.getCode())).thenReturn(jina);
			when(readerAssistantService.readAndFetchContent(eq(request.getUrl()), anyMap()))
				.thenReturn(JinaReadAndFetchContentResponse.builder()
					.data(JinaReadAndFetchContentResponse.Data.builder().title("标题").description("描述").content("正文").build())
					.build());
			when(modelService.listEnabledModels(any())).thenReturn(List.of(parseModel(ModelSupportEnums.JINA_READER)));
			request.setSettings(".article");
			assertThat(controller.crawleDocument(request).getData()).isEqualTo("标题描述正文");
			verify(readerAssistantService).readAndFetchContent(eq(request.getUrl()), argThat(headers ->
				".article".equals(headers.get("X-Target-Selector")) && "Bearer jina-key".equals(headers.get("Authorization"))));
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void summaryDoesNotLoadModelWhenPreSummaryIsDisabled() {
		AiDocumentEntity document = document(100L);
		document.setDatasetId(10L);
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setPreSummary(YesNoEnum.NO.getCode());
		when(datasetMapper.selectById(10L)).thenReturn(dataset);

		service.summaryDocument(document);

		verifyNoInteractions(modelProvider, sliceService, documentMapper);
	}

	@Test
	void fourDimensionVisibilitySavesReadsBackAndClearsThroughDocumentUpdate() {
		var mapper = mock(AiDocumentRoleMapper.class);
		var visibility = spy(new AiDocumentRoleServiceImpl(mock(RemoteRoleService.class)));
		ReflectionTestUtils.setField(visibility, "baseMapper", mapper);
		ReflectionTestUtils.setField(service, "documentRoleService", visibility);
		List<AiDocumentRoleEntity> stored = new ArrayList<>();
		when(mapper.delete(any())).thenAnswer(invocation -> {
			int count = stored.size();
			stored.clear();
			return count;
		});
		doAnswer(invocation -> {
			stored.addAll(invocation.<Collection<AiDocumentRoleEntity>>getArgument(0));
			return true;
		}).when(visibility).saveBatch(anyCollection());
		when(mapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(stored));
		var document = document(100L);
		when(documentMapper.updateById(document)).thenReturn(1);
		when(documentMapper.selectById(100L)).thenReturn(document);
		List<VisibleUser> items = new ArrayList<>();
		for (String type : List.of("user", "dept", "post", "role")) {
			var item = new VisibleUser();
			item.setType(type);
			item.setId(7L);
			item.setName(type + "名称");
			items.add(item);
		}
		items.add(items.get(0));
		document.setVisibleUsers(items);
		document.setRoleIds(List.of(99L));

		assertThat(service.updateDocument(document)).isTrue();
		assertThat(stored).hasSize(4);
		assertThat(stored).extracting(AiDocumentRoleEntity::getDocumentId).containsOnly(100L);
		assertThat(stored).extracting(AiDocumentRoleEntity::getRoleId).containsOnly(7L);
		assertThat(service.getDocumentById(100L, true).getVisibleUsers())
			.extracting(VisibleUser::getType, VisibleUser::getId, VisibleUser::getName)
			.containsExactly(org.assertj.core.groups.Tuple.tuple("user", 7L, "user名称"),
					org.assertj.core.groups.Tuple.tuple("dept", 7L, "dept名称"),
					org.assertj.core.groups.Tuple.tuple("post", 7L, "post名称"),
					org.assertj.core.groups.Tuple.tuple("role", 7L, "role名称"));

		document.setVisibleUsers(List.of());
		assertThat(service.updateDocument(document)).isTrue();
		assertThat(stored).isEmpty();
		assertThat(service.getDocumentById(100L, true).getVisibleUsers()).isEmpty();
		verify(visibility, times(1)).saveBatch(anyCollection());
		verify(visibility, never()).replaceRoleIds(any(), any());
	}

	@Test
	void getDocumentByIdDoesNotLoadRoleIdsByDefault() {
		AiDocumentEntity document = document(100L);
		when(documentMapper.selectById(100L)).thenReturn(document);

		AiDocumentEntity result = service.getDocumentById(100L, false);

		assertThat(result.getRoleIds()).isNull();
		verify(documentRoleService, never()).listRoleIds(any());
	}

	@Test
	void getDocumentByIdLoadsRoleIdsOnlyWhenRequested() {
		AiDocumentEntity document = document(100L);
		when(documentMapper.selectById(100L)).thenReturn(document);
		when(documentRoleService.listRoleIds(100L)).thenReturn(List.of(1L, 2L));

		AiDocumentEntity result = service.getDocumentById(100L, true);

		assertThat(result.getRoleIds()).containsExactly(1L, 2L);
	}

	@Test
	void updateKeepsRolesWhenRoleIdsIsNull() {
		AiDocumentEntity document = document(100L);
		when(documentMapper.updateById(document)).thenReturn(1);

		assertThat(service.updateDocument(document)).isTrue();

		verify(documentRoleService, never()).replaceRoleIds(any(), any());
	}

	@Test
	void updateClearsRolesWhenRoleIdsIsEmpty() {
		AiDocumentEntity document = document(100L);
		document.setRoleIds(List.of());
		when(documentMapper.updateById(document)).thenReturn(1);

		assertThat(service.updateDocument(document)).isTrue();

		verify(documentRoleService).replaceRoleIds(100L, List.of());
	}

	@Test
	void updateCompletelyReplacesNonEmptyRoleIds() {
		AiDocumentEntity document = document(100L);
		document.setRoleIds(List.of(1L, 2L));
		when(documentMapper.updateById(document)).thenReturn(1);

		assertThat(service.updateDocument(document)).isTrue();

		verify(documentRoleService).replaceRoleIds(100L, List.of(1L, 2L));
	}

	@Test
	void updateDoesNotReplaceRolesWhenDocumentUpdateFails() {
		AiDocumentEntity document = document(100L);
		document.setRoleIds(List.of(1L));
		when(documentMapper.updateById(document)).thenReturn(0);

		assertThat(service.updateDocument(document)).isFalse();

		verify(documentRoleService, never()).replaceRoleIds(any(), any());
	}

	@Test
	void deleteAlsoRemovesDocumentRoleRows() {
		when(documentMapper.deleteBatchIds(List.of(100L, 101L))).thenReturn(2);

		assertThat(service.removeDocumentAndSliceBatchByIds(List.of(100L, 101L))).isTrue();

		verify(sliceService).removeSliceAndEmbeddingByDocumentId(100L);
		verify(sliceService).removeSliceAndEmbeddingByDocumentId(101L);
		verify(documentRoleService).removeByDocumentIds(List.of(100L, 101L));
	}

	@Test
	void slicesAreRemovedBeforeDocumentOnDelete() {
		when(documentMapper.deleteBatchIds(List.of(100L))).thenReturn(1);

		assertThat(service.removeDocumentAndSliceBatchByIds(List.of(100L))).isTrue();

		InOrder deletionOrder = inOrder(sliceService, documentMapper);
		deletionOrder.verify(sliceService).removeSliceAndEmbeddingByDocumentId(100L);
		deletionOrder.verify(documentMapper).deleteBatchIds(List.of(100L));
	}

	@Test
	void roleIdsIsAbsentFromJsonUntilExplicitlyLoaded() throws Exception {
		AiDocumentEntity document = document(100L);
		ObjectMapper objectMapper = new ObjectMapper();

		assertThat(objectMapper.writeValueAsString(document)).doesNotContain("\"roleIds\"");

		document.setRoleIds(List.of());
		assertThat(objectMapper.writeValueAsString(document)).contains("\"roleIds\":[]");
	}

	private AiDocumentEntity document(Long id) {
		AiDocumentEntity document = new AiDocumentEntity();
		document.setId(id);
		return document;
	}

	private static AiModelEntity parseModel(ModelSupportEnums code) {
		AiModelEntity model = new AiModelEntity();
		model.setModelName(code.getCode());
		return model;
	}

}
