package com.shiwensoft.frame.aigc.support.aitender;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiTenderReferenceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceTypeEnum;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceChunkMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceMapper;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiTenderReferenceService} 单元测试。
 *
 * @author frame
 * @date 2026-08-11
 */
@ExtendWith(MockitoExtension.class)
class AiTenderReferenceServiceTests {

	@Mock
	private AiTenderReferenceMapper referenceMapper;

	@Mock
	private AiTenderReferenceChunkMapper chunkMapper;

	@Mock
	private AiDatasetMapper datasetMapper;

	@Mock
	private AiSliceService sliceService;

	@Mock
	private RemoteFileService remoteFileService;

	@Mock
	private AiTenderSourceDocumentParser documentParser;

	@Mock
	private AiTenderReferenceExecutor referenceExecutor;

	private AiTenderReferenceService service;

	@BeforeEach
	void setUp() {
		service = new AiTenderReferenceService(referenceMapper, chunkMapper, datasetMapper, sliceService,
				remoteFileService, documentParser, referenceExecutor, new ObjectMapper());
	}

	@Test
	void recallPassesRunSubjectSnapshotToDatasetRecall() {
		AiTenderReferenceEntity reference = new AiTenderReferenceEntity();
		reference.setId(100L);
		reference.setProjectId(1L);
		reference.setReferenceType(AiTenderReferenceTypeEnum.DATASET);
		reference.setDatasetId(10L);
		reference.setDatasetName("角色受限知识库");
		reference.setStatus(AiTenderReferenceStatusEnum.READY);
		when(referenceMapper.selectByProject(1L, 1L)).thenReturn(List.of(reference));
		when(chunkMapper.selectReadyByProject(1L, 1L)).thenReturn(List.of());

		AiSliceReCallDTO recalled = new AiSliceReCallDTO();
		recalled.setContent("角色受限文档内容");
		recalled.setScore("0.9");
		when(sliceService.recall(any(AiSliceReCallRequestDTO.class))).thenReturn(List.of(recalled));

		var subject = new VisibilitySubject(1L, List.of(2L), List.of(3L), List.of(20L, 30L));
		String result = service.recall(1L, "投标方案", 1L, subject.roleIds(), subject);

		assertThat(result).contains("角色受限文档内容");
		ArgumentCaptor<AiSliceReCallRequestDTO> requestCaptor = ArgumentCaptor.forClass(AiSliceReCallRequestDTO.class);
		verify(sliceService).recall(requestCaptor.capture());
		assertThat(requestCaptor.getValue().getRoleIds()).containsExactly(20L, 30L);
		assertThat(requestCaptor.getValue().getVisibilitySubject()).isEqualTo(subject);
	}

}
