package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.datareport.AiDataReportGenerationService;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiDataReportCreateDTO;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataReportMapper;
import com.shiwensoft.frame.aigc.support.datareport.AiDataReportBodyProcessor;
import com.shiwensoft.frame.aigc.support.datareport.AiDataReportRenderer;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiDataReportServiceImplTests {

	@Test
	void createFreezesChartRowsSubmittedByFrontend() {
		AiDataReportMapper reportMapper = mock(AiDataReportMapper.class);
		AiDataMapper dataMapper = mock(AiDataMapper.class);
		AiDataReportGenerationService generationService = mock(AiDataReportGenerationService.class);
		AiDataEntity data = new AiDataEntity();
		data.setDatasetName("销售数据");
		when(dataMapper.selectById(2L)).thenReturn(data);
		doAnswer(invocation -> {
			invocation.<AiDataReportEntity>getArgument(0).setReportId(3L);
			return 1;
		}).when(reportMapper).insert(any(AiDataReportEntity.class));

		AiDataReportSource source = new AiDataReportSource();
		source.setRecordId(10L);
		source.setQuestion("各区域销售额");
		source.setAnswer("""
				| 区域 | 销售额 |
				| --- | --- |
				| 错误覆盖值 | 999 |
				""");
		source.setChartType("1");
		LinkedHashMap<String, Object> row = new LinkedHashMap<>();
		row.put("区域", "华东");
		row.put("销售额", 120);
		source.setRows(List.of(row));
		LinkedHashMap<String, Object> chartOption = new LinkedHashMap<>();
		chartOption.put("xAxis", Map.of("data", List.of("华东")));
		chartOption.put("series", List.of(Map.of("type", "line", "data", List.of(120))));
		source.setChartOption(chartOption);
		AiDataReportCreateDTO dto = new AiDataReportCreateDTO();
		dto.setDataId(2L);
		dto.setModelName("chat-model-ref");
		dto.setSources(List.of(source));

		TenantContextHolder.setTenantId(1L);
		try {
			AiDataReportServiceImpl service = new AiDataReportServiceImpl(reportMapper,
					dataMapper, generationService, new AiDataReportRenderer(),
					new AiDataReportBodyProcessor());

			service.create(dto);

			ArgumentCaptor<AiDataReportEntity> reportCaptor =
					ArgumentCaptor.forClass(AiDataReportEntity.class);
			verify(reportMapper).insert(reportCaptor.capture());
			assertThat(reportCaptor.getValue().getThemeCode()).isEqualTo("business-gray");
			List<AiDataReportSource> frozen = JSONUtil.toList(
					JSONUtil.parseArray(reportCaptor.getValue().getSourceSnapshotJson()),
					AiDataReportSource.class);
			assertThat(frozen).hasSize(1);
			AiDataReportSource frozenSource = frozen.get(0);
			assertThat(frozenSource.getQuestion()).isEqualTo("各区域销售额");
			assertThat(frozenSource.getRows()).hasSize(1);
			assertThat(frozenSource.getRows().get(0))
				.containsEntry("区域", "华东")
				.containsEntry("销售额", 120);
			assertThat(JSONUtil.toJsonStr(frozenSource.getChartOption()))
				.isEqualTo(JSONUtil.toJsonStr(chartOption));
			verify(generationService).generate(3L, 1L, "chat-model-ref");
		}
		finally {
			TenantContextHolder.clear();
		}
	}

	@Test
	void createTruncatesGeneratedTitleToDatabaseLimit() {
		AiDataReportMapper reportMapper = mock(AiDataReportMapper.class);
		AiDataMapper dataMapper = mock(AiDataMapper.class);
		AiDataEntity data = new AiDataEntity();
		data.setDatasetName("数".repeat(255));
		when(dataMapper.selectById(2L)).thenReturn(data);
		doAnswer(invocation -> {
			invocation.<AiDataReportEntity>getArgument(0).setReportId(3L);
			return 1;
		}).when(reportMapper).insert(any(AiDataReportEntity.class));

		AiDataReportSource source = new AiDataReportSource();
		source.setRecordId(10L);
		source.setQuestion("各区域销售额");
		LinkedHashMap<String, Object> row = new LinkedHashMap<>();
		row.put("区域", "华东");
		source.setRows(List.of(row));
		AiDataReportCreateDTO dto = new AiDataReportCreateDTO();
		dto.setDataId(2L);
		dto.setSources(List.of(source));

		TenantContextHolder.setTenantId(1L);
		try {
			AiDataReportServiceImpl service = new AiDataReportServiceImpl(reportMapper,
					dataMapper, mock(AiDataReportGenerationService.class),
					new AiDataReportRenderer(), new AiDataReportBodyProcessor());

			service.create(dto);

			ArgumentCaptor<AiDataReportEntity> reportCaptor =
					ArgumentCaptor.forClass(AiDataReportEntity.class);
			verify(reportMapper).insert(reportCaptor.capture());
			assertThat(reportCaptor.getValue().getTitle())
				.hasSize(255)
				.endsWith("数据分析报告");
		}
		finally {
			TenantContextHolder.clear();
		}
	}

	@Test
	void saveBodyOverwritesCurrentBodyAndPreviewRebuildsLatestShell() {
		AiDataReportMapper reportMapper = mock(AiDataReportMapper.class);
		AiDataMapper dataMapper = mock(AiDataMapper.class);
		AiDataReportEntity report = new AiDataReportEntity();
		report.setReportId(1L);
		report.setDataId(2L);
		report.setTitle("销售报告");
		report.setThemeCode("tech-blue");
		report.setSourceSnapshotJson("[]");
		when(reportMapper.selectById(1L)).thenReturn(report);

		AiDataEntity data = new AiDataEntity();
		data.setDatasetName("销售数据");
		when(dataMapper.selectById(2L)).thenReturn(data);

		AiDataReportServiceImpl service = new AiDataReportServiceImpl(reportMapper,
				dataMapper, mock(AiDataReportGenerationService.class),
				new AiDataReportRenderer(), new AiDataReportBodyProcessor());
		String bodyHtml = "<section class=\"report-section\"><h2>手工报告</h2></section>";

		service.saveBody(1L, bodyHtml);

		verify(reportMapper).updateById(report);
		assertThat(report.getBodyHtml()).contains("手工报告");
		assertThat(service.body(1L)).contains("手工报告").doesNotContain("<html");
		assertThat(service.preview(1L))
			.contains("<h1>销售报告</h1>")
			.contains("手工报告");
		assertThat(new String(service.exportHtml(1L), StandardCharsets.UTF_8))
			.contains("<h1>销售报告</h1>")
			.contains("手工报告");
	}

	@Test
	void changeThemeRemainsAvailableAfterBodyEditing() {
		AiDataReportMapper reportMapper = mock(AiDataReportMapper.class);
		AiDataReportEntity report = new AiDataReportEntity();
		report.setReportId(1L);
		report.setBodyHtml("<section>已编辑</section>");
		when(reportMapper.selectById(1L)).thenReturn(report);
		AiDataReportServiceImpl service = new AiDataReportServiceImpl(reportMapper,
				mock(AiDataMapper.class), mock(AiDataReportGenerationService.class),
				new AiDataReportRenderer(), new AiDataReportBodyProcessor());

		service.changeTheme(1L, "fresh-green");

		assertThat(report.getThemeCode()).isEqualTo("fresh-green");
		verify(reportMapper).updateById(report);
	}

	@Test
	void sharedReportUsesExplicitHtmlPath() {
		AiDataReportMapper reportMapper = mock(AiDataReportMapper.class);
		AiDataReportEntity report = new AiDataReportEntity();
		report.setReportId(1L);
		report.setDataId(2L);
		report.setShareEnabled("1");
		report.setShareToken("share-token");
		when(reportMapper.selectById(1L)).thenReturn(report);

		AiDataReportServiceImpl service = new AiDataReportServiceImpl(reportMapper,
				mock(AiDataMapper.class), mock(AiDataReportGenerationService.class),
				new AiDataReportRenderer(), new AiDataReportBodyProcessor());

		assertThat(service.get(1L).getSharePath())
			.isEqualTo("/knowledge/aiDataReport/share/html/share-token");
	}
}
