package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.datareport.AiDataReportGenerationService;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.constant.AiChartTypeEnums;
import com.shiwensoft.frame.aigc.constant.AiDataReportStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiDataReportCreateDTO;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataReportMapper;
import com.shiwensoft.frame.aigc.service.AiDataReportService;
import com.shiwensoft.frame.aigc.support.datareport.AiDataReportBodyProcessor;
import com.shiwensoft.frame.aigc.support.datareport.AiDataReportRenderer;
import com.shiwensoft.frame.aigc.vo.AiDataReportVO;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * AI 问数数据报告服务实现。
 */
@Service
@RequiredArgsConstructor
public class AiDataReportServiceImpl implements AiDataReportService {

	private static final int MAX_TITLE_LENGTH = 255;

	private static final String DEFAULT_TITLE_SUFFIX = "数据分析报告";

	private final AiDataReportMapper reportMapper;

	private final AiDataMapper dataMapper;

	private final AiDataReportGenerationService generationService;

	private final AiDataReportRenderer renderer;

	private final AiDataReportBodyProcessor bodyProcessor;

	@Override
	public IPage<AiDataReportVO> page(Page<AiDataReportEntity> page, Long dataId, String title) {
		IPage<AiDataReportEntity> result = reportMapper.selectPage(page,
				Wrappers.<AiDataReportEntity>lambdaQuery()
					.eq(dataId != null, AiDataReportEntity::getDataId, dataId)
					.like(StrUtil.isNotBlank(title), AiDataReportEntity::getTitle, title)
					.orderByDesc(AiDataReportEntity::getCreateTime));
		Map<Long, String> datasetNames = loadDatasetNames(result.getRecords());
		return result.convert(report -> toVO(report, datasetNames.get(report.getDataId())));
	}

	@Override
	public AiDataReportVO create(AiDataReportCreateDTO dto) {
		AiDataEntity data = requireData(dto.getDataId());
		List<AiDataReportSource> sources = freezeSources(dto.getSources());
		List<Long> recordIds = sources.stream().map(AiDataReportSource::getRecordId).toList();
		AiDataReportEntity report = new AiDataReportEntity();
		report.setDataId(dto.getDataId());
		report.setTitle(resolveTitle(dto.getTitle(), data.getDatasetName()));
		report.setRequirementText(StrUtil.trim(dto.getRequirementText()));
		report.setThemeCode(renderer.normalizeTheme(dto.getThemeCode()));
		report.setGenerationStatus(AiDataReportStatusEnums.GENERATING.getCode());
		report.setSourceRecordIds(JSONUtil.toJsonStr(recordIds));
		report.setSourceSnapshotJson(JSONUtil.toJsonStr(sources));
		report.setShareEnabled(YesNoEnum.NO.getCode());
		report.setTenantId(tenantId());
		reportMapper.insert(report);
		generationService.generate(report.getReportId(), tenantId(), StrUtil.trim(dto.getModelName()));
		return toVO(report);
	}

	@Override
	public AiDataReportVO changeTheme(Long reportId, String themeCode) {
		AiDataReportEntity report = requireReport(reportId);
		report.setThemeCode(renderer.normalizeTheme(themeCode));
		reportMapper.updateById(report);
		return toVO(report);
	}

	@Override
	public AiDataReportVO saveBody(Long reportId, String bodyHtml) {
		AiDataReportEntity report = requireReport(reportId);
		report.setBodyHtml(bodyProcessor.normalizeEdited(bodyHtml, frozenSources(report)));
		reportMapper.updateById(report);
		return toVO(report);
	}

	@Override
	public AiDataReportVO changeShare(Long reportId, boolean enabled) {
		AiDataReportEntity report = requireReport(reportId);
		if (enabled) {
			if (!YesNoEnum.YES.getCode().equals(report.getShareEnabled())) {
				String shareToken = IdUtil.fastSimpleUUID();
				reportMapper.update(null, Wrappers.<AiDataReportEntity>lambdaUpdate()
					.eq(AiDataReportEntity::getReportId, reportId)
					.set(AiDataReportEntity::getShareEnabled, YesNoEnum.YES.getCode())
					.set(AiDataReportEntity::getShareToken, shareToken));
				report.setShareEnabled(YesNoEnum.YES.getCode());
				report.setShareToken(shareToken);
			}
		}
		else {
			reportMapper.update(null, Wrappers.<AiDataReportEntity>lambdaUpdate()
				.eq(AiDataReportEntity::getReportId, reportId)
				.set(AiDataReportEntity::getShareEnabled, YesNoEnum.NO.getCode())
				.set(AiDataReportEntity::getShareToken, null));
			report.setShareEnabled(YesNoEnum.NO.getCode());
			report.setShareToken(null);
		}
		return toVO(report);
	}

	@Override
	public AiDataReportVO get(Long reportId) {
		return toVO(requireReport(reportId));
	}

	@Override
	public String preview(Long reportId) {
		return render(requireReport(reportId));
	}

	@Override
	public String body(Long reportId) {
		AiDataReportEntity report = requireReport(reportId);
		if (StrUtil.isBlank(report.getBodyHtml())) {
			throw new CheckedException("报告尚未生成完成");
		}
		return report.getBodyHtml();
	}

	@Override
	public String sharedPreview(String token) {
		AiDataReportEntity report = reportMapper.selectSharedByToken(token);
		if (report == null) {
			throw new CheckedException("分享链接不存在或已关闭");
		}
		return withTenant(report.getTenantId(), () -> render(report));
	}

	@Override
	public byte[] exportHtml(Long reportId) {
		return preview(reportId).getBytes(StandardCharsets.UTF_8);
	}

	@Override
	public void remove(Long reportId) {
		requireReport(reportId);
		reportMapper.deleteById(reportId);
	}

	private List<AiDataReportSource> freezeSources(List<AiDataReportSource> selectedSources) {
		List<Long> recordIds = selectedSources.stream().map(AiDataReportSource::getRecordId).toList();
		if (recordIds.stream().distinct().count() != recordIds.size()) {
			throw new CheckedException("报告素材不能重复选择");
		}
		return selectedSources.stream().map(this::normalizeSource).toList();
	}

	private AiDataReportSource normalizeSource(AiDataReportSource selected) {
		List<LinkedHashMap<String, Object>> rows = normalizeSubmittedRows(selected.getRows());
		if (CollUtil.isEmpty(rows)) {
			throw new CheckedException("部分问数结果缺少结构化数据，请重新选择");
		}
		AiDataReportSource source = new AiDataReportSource();
		source.setRecordId(selected.getRecordId());
		source.setQuestion(StrUtil.trim(selected.getQuestion()));
		source.setAnswer(selected.getAnswer());
		source.setChartType(AiChartTypeEnums.getEnumByCode(selected.getChartType()) == null
				? null : selected.getChartType());
		source.setChartOption(selected.getChartOption());
		source.setCreateTime(selected.getCreateTime());
		source.setRows(rows);
		return source;
	}

	private List<LinkedHashMap<String, Object>> normalizeSubmittedRows(
			List<LinkedHashMap<String, Object>> submittedRows) {
		if (CollUtil.isEmpty(submittedRows)) {
			return List.of();
		}
		List<LinkedHashMap<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> submittedRow : submittedRows) {
			if (MapUtil.isEmpty(submittedRow)) {
				continue;
			}
			LinkedHashMap<String, Object> row = new LinkedHashMap<>();
			submittedRow.forEach((key, value) -> {
				String column = StrUtil.blankToDefault(StrUtil.trim(key), "未命名列");
				row.put(column, value == null || value instanceof Number || value instanceof Boolean
						|| value instanceof CharSequence ? value : String.valueOf(value));
			});
			if (MapUtil.isNotEmpty(row)) {
				rows.add(row);
			}
		}
		return rows;
	}

	private String render(AiDataReportEntity report) {
		if (StrUtil.isBlank(report.getBodyHtml())) {
			throw new CheckedException("报告尚未生成完成");
		}
		AiDataEntity data = requireData(report.getDataId());
		return renderer.render(report.getBodyHtml(), report.getTitle(), data.getDatasetName(),
				report.getThemeCode(), report.getGeneratedTime(), frozenSources(report));
	}

	private List<AiDataReportSource> frozenSources(AiDataReportEntity report) {
		if (StrUtil.isBlank(report.getSourceSnapshotJson())) {
			return List.of();
		}
		return JSONUtil.toList(JSONUtil.parseArray(report.getSourceSnapshotJson()), AiDataReportSource.class);
	}

	private AiDataReportVO toVO(AiDataReportEntity report) {
		AiDataEntity data = dataMapper.selectById(report.getDataId());
		return toVO(report, data == null ? StrUtil.EMPTY : data.getDatasetName());
	}

	private AiDataReportVO toVO(AiDataReportEntity report, String datasetName) {
		AiDataReportVO vo = new AiDataReportVO();
		vo.setReportId(report.getReportId());
		vo.setDataId(report.getDataId());
		vo.setDatasetName(StrUtil.nullToEmpty(datasetName));
		vo.setTitle(report.getTitle());
		vo.setRequirementText(report.getRequirementText());
		vo.setThemeCode(report.getThemeCode());
		vo.setGenerationStatus(report.getGenerationStatus());
		vo.setErrorMessage(report.getErrorMessage());
		vo.setHasContent(StrUtil.isNotBlank(report.getBodyHtml()));
		vo.setRecordIds(StrUtil.isBlank(report.getSourceRecordIds())
				? List.of() : JSONUtil.toList(report.getSourceRecordIds(), Long.class));
		vo.setShareEnabled(report.getShareEnabled());
		if (YesNoEnum.YES.getCode().equals(report.getShareEnabled()) && StrUtil.isNotBlank(report.getShareToken())) {
			vo.setSharePath("/knowledge/aiDataReport/share/html/" + report.getShareToken());
		}
		vo.setGeneratedTime(report.getGeneratedTime());
		vo.setCreateTime(report.getCreateTime());
		vo.setUpdateTime(report.getUpdateTime());
		return vo;
	}

	private Map<Long, String> loadDatasetNames(List<AiDataReportEntity> reports) {
		List<Long> dataIds = reports.stream()
			.map(AiDataReportEntity::getDataId)
			.filter(id -> id != null)
			.distinct()
			.toList();
		if (CollUtil.isEmpty(dataIds)) {
			return Map.of();
		}
		Map<Long, String> names = new LinkedHashMap<>();
		for (AiDataEntity data : dataMapper.selectByIds(dataIds)) {
			if (data != null && data.getDataId() != null) {
				names.put(data.getDataId(), data.getDatasetName());
			}
		}
		return names;
	}

	private AiDataEntity requireData(Long dataId) {
		AiDataEntity data = dataMapper.selectById(dataId);
		if (data == null) {
			throw new CheckedException("AI 问数数据集不存在");
		}
		return data;
	}

	private String resolveTitle(String submittedTitle, String datasetName) {
		String title = StrUtil.trim(submittedTitle);
		if (StrUtil.isNotBlank(title)) {
			return title;
		}
		int datasetLength = MAX_TITLE_LENGTH - DEFAULT_TITLE_SUFFIX.length();
		return StrUtil.subPre(StrUtil.nullToEmpty(datasetName), datasetLength) + DEFAULT_TITLE_SUFFIX;
	}

	private AiDataReportEntity requireReport(Long reportId) {
		AiDataReportEntity report = reportMapper.selectById(reportId);
		if (report == null) {
			throw new CheckedException("数据报告不存在");
		}
		return report;
	}

	private Long tenantId() {
		Long tenantId = TenantContextHolder.getTenantId();
		if (tenantId == null) {
			throw new CheckedException("缺少租户上下文");
		}
		return tenantId;
	}

	private <T> T withTenant(Long tenantId, Supplier<T> action) {
		Long previous = TenantContextHolder.getTenantId();
		TenantContextHolder.clear();
		TenantContextHolder.setTenantId(tenantId);
		try {
			return action.get();
		}
		finally {
			TenantContextHolder.clear();
			if (previous != null) {
				TenantContextHolder.setTenantId(previous);
			}
		}
	}
}
