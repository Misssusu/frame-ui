package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.StrategyFactory;
import com.shiwensoft.frame.aigc.support.handler.source.ManualQaSourceTypeHandler;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiSliceServiceImpl} 文档删除旁路单元测试。
 *
 * @author frame
 * @date 2026-08-10
 */
@ExtendWith(MockitoExtension.class)
class AiSliceServiceImplTests {

	@Mock
	private AiSliceMapper sliceMapper;

	@Mock
	private EmbeddingStoreService embeddingStoreService;

	@Mock
	private AiDocumentMapper documentMapper;

	@Mock
	private AiDocumentRoleService documentRoleService;

	@Mock
	private AiDatasetMapper datasetMapper;

	@Mock
	private StrategyFactory strategyFactory;

	@Mock
	private ManualQaSourceTypeHandler manualQaSourceTypeHandler;

	@Mock
	private ModelProvider modelProvider;

	@InjectMocks
	private AiSliceServiceImpl service;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(service, "baseMapper", sliceMapper);
	}

	@Test
	void embedSliceRemovesRoleRowsWhenItDeletesOrphanDocument() {
		AiDocumentEntity document = new AiDocumentEntity();
		document.setId(100L);
		document.setDatasetId(10L);
		when(sliceMapper.selectList(any())).thenReturn(List.of());
		when(datasetMapper.selectById(10L)).thenReturn(null);
		when(documentMapper.deleteById(100L)).thenReturn(1);

		service.embedSlice(document, SliceStatusEnums.UNSLICED);

		verify(documentRoleService).removeByDocumentIds(List.of(100L));
	}

}
