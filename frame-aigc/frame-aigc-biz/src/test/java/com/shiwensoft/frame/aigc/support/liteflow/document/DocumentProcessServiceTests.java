package com.shiwensoft.frame.aigc.support.liteflow.document;

import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 文档重试与孤儿文档清理测试。
 *
 * @author frame
 * @date 2026/08/27
 */
@ExtendWith(MockitoExtension.class)
class DocumentProcessServiceTests {

	@Mock
	private FlowExecutor flowExecutor;

	@Mock
	private AiDocumentService aiDocumentService;

	@Mock
	private AiDatasetMapper datasetMapper;

	@InjectMocks
	private DocumentProcessService service;

	@AfterEach
	void tearDown() {
		TenantContextHolder.clear();
	}

	@ParameterizedTest
	@EnumSource(SourceTypeEnums.class)
	void retryRemovesOrphanDocumentAndSlicesWithoutRunningAnyChain(SourceTypeEnums sourceType) {
		TenantContextHolder.setTenantId(99L);
		when(aiDocumentService.getById(11L)).thenReturn(document(sourceType.getType()));
		when(datasetMapper.selectById(21L)).thenAnswer(invocation -> {
			assertThat(TenantContextHolder.getTenantId()).isEqualTo(31L);
			return null;
		});
		when(aiDocumentService.removeDocumentAndSliceBatchByIds(List.of(11L))).thenAnswer(invocation -> {
			assertThat(TenantContextHolder.getTenantId()).isEqualTo(31L);
			return Boolean.TRUE;
		});

		service.retryDocument(11L, 31L);

		verify(aiDocumentService).removeDocumentAndSliceBatchByIds(List.of(11L));
		verifyNoInteractions(flowExecutor);
		assertThat(TenantContextHolder.getTenantId()).isEqualTo(99L);
	}

	@ParameterizedTest
	@CsvSource({ "1," + DocumentNodeConstants.CHAIN_RETRY_DOCUMENT,
			"2," + DocumentNodeConstants.CHAIN_RETRY_DOCUMENT,
			"3," + DocumentNodeConstants.CHAIN_RETRY_EXCEL_QA,
			"4," + DocumentNodeConstants.CHAIN_RETRY_DOCUMENT,
			"5," + DocumentNodeConstants.CHAIN_RETRY_MANUAL_QA })
	void retryKeepsOriginalChainWhenDatasetExists(String sourceType, String chainName) {
		when(aiDocumentService.getById(11L)).thenReturn(document(sourceType));
		when(datasetMapper.selectById(21L)).thenReturn(new AiDatasetEntity());
		LiteflowResponse response = mock(LiteflowResponse.class);
		when(response.isSuccess()).thenReturn(true);
		when(response.getContextBean(DocumentContext.class)).thenReturn(new DocumentContext());
		when(flowExecutor.execute2Resp(eq(chainName), isNull(), any(DocumentContext.class))).thenReturn(response);

		service.retryDocument(11L, 31L);

		verify(flowExecutor).execute2Resp(eq(chainName), isNull(),
				argThat((DocumentContext context) -> Long.valueOf(11L).equals(context.getDocumentId())));
		verify(aiDocumentService, never()).removeDocumentAndSliceBatchByIds(any());
	}

	@Test
	void retryDoesNothingWhenDocumentIsAlreadyMissing() {
		service.retryDocument(11L, 31L);

		verifyNoInteractions(datasetMapper, flowExecutor);
		verify(aiDocumentService, never()).removeDocumentAndSliceBatchByIds(any());
	}

	@Test
	void removeOrphanReturnsTrueWhenDatasetIsMissing() {
		when(aiDocumentService.getById(11L)).thenReturn(document(SourceTypeEnums.UPLOAD.getType()));

		assertThat(service.removeOrphanDocumentIfDatasetMissing(11L)).isTrue();
		verify(aiDocumentService).removeDocumentAndSliceBatchByIds(List.of(11L));
		verifyNoInteractions(flowExecutor);
	}

	@Test
	void removeOrphanReturnsFalseWhenDatasetExists() {
		when(aiDocumentService.getById(11L)).thenReturn(document(SourceTypeEnums.UPLOAD.getType()));
		when(datasetMapper.selectById(21L)).thenReturn(new AiDatasetEntity());

		assertThat(service.removeOrphanDocumentIfDatasetMissing(11L)).isFalse();
		verify(aiDocumentService, never()).removeDocumentAndSliceBatchByIds(any());
	}

	@Test
	void retryDoesNotDeleteDocumentWhenDatasetQueryFails() {
		when(aiDocumentService.getById(11L)).thenReturn(document(SourceTypeEnums.UPLOAD.getType()));
		RuntimeException failure = new IllegalStateException("知识库查询失败");
		when(datasetMapper.selectById(21L)).thenThrow(failure);

		assertThatThrownBy(() -> service.retryDocument(11L, 31L)).hasCause(failure);

		verify(aiDocumentService, never()).removeDocumentAndSliceBatchByIds(any());
		verifyNoInteractions(flowExecutor);
	}

	@Test
	void retryDoesNotRunChainWhenOrphanCleanupFails() {
		TenantContextHolder.setTenantId(99L);
		when(aiDocumentService.getById(11L)).thenReturn(document(SourceTypeEnums.UPLOAD.getType()));
		RuntimeException failure = new IllegalStateException("孤儿文档清理失败");
		when(aiDocumentService.removeDocumentAndSliceBatchByIds(List.of(11L))).thenThrow(failure);

		assertThatThrownBy(() -> service.retryDocument(11L, 31L)).hasCause(failure);

		verifyNoInteractions(flowExecutor);
		assertThat(TenantContextHolder.getTenantId()).isEqualTo(99L);
	}

	private AiDocumentEntity document(String sourceType) {
		AiDocumentEntity document = new AiDocumentEntity();
		document.setId(11L);
		document.setDatasetId(21L);
		document.setSourceType(sourceType);
		return document;
	}

}
