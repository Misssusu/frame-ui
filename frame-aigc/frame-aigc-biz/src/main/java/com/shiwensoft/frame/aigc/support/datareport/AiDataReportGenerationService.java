package com.shiwensoft.frame.aigc.support.datareport;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.AiDataReportStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.entity.AiDataReportEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataReportMapper;
import com.shiwensoft.frame.aigc.support.datareport.AiDataReportComposer;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据报告异步编排任务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDataReportGenerationService {

	private final AiDataReportMapper reportMapper;

	private final AiDataMapper dataMapper;

	private final AiDataReportComposer composer;

	/**
	 * 异步编排报告正文
	 * @param reportId 报告 ID
	 * @param tenantId 租户 ID
	 * @param modelName 生成模型引用
	 */
	@Async
	public void generate(Long reportId, Long tenantId, String modelName) {
		Long previousTenantId = TenantContextHolder.getTenantId();
		TenantContextHolder.clear();
		TenantContextHolder.setTenantId(tenantId);
		try {
			AiDataReportEntity report = reportMapper.selectById(reportId);
			if (report == null
					|| !AiDataReportStatusEnums.GENERATING.getCode().equals(report.getGenerationStatus())) {
				return;
			}
			AiDataEntity data = dataMapper.selectById(report.getDataId());
			if (data == null) {
				throw new IllegalStateException("数据集不存在");
			}
			List<AiDataReportSource> sources = JSONUtil.toList(
					JSONUtil.parseArray(report.getSourceSnapshotJson()), AiDataReportSource.class);
			String bodyHtml = composer.compose(modelName, report.getTitle(), report.getRequirementText(),
					data.getDatasetName(), sources);
			reportMapper.update(null, Wrappers.<AiDataReportEntity>lambdaUpdate()
				.eq(AiDataReportEntity::getReportId, reportId)
				.eq(AiDataReportEntity::getTenantId, tenantId)
				.set(AiDataReportEntity::getBodyHtml, bodyHtml)
				.set(AiDataReportEntity::getGenerationStatus, AiDataReportStatusEnums.SUCCESS.getCode())
				.set(AiDataReportEntity::getErrorMessage, null)
				.set(AiDataReportEntity::getGeneratedTime, LocalDateTime.now())
				.set(AiDataReportEntity::getUpdateTime, LocalDateTime.now()));
		}
		catch (Exception exception) {
			log.error("AI 问数数据报告生成失败, reportId={}", reportId, exception);
			reportMapper.update(null, Wrappers.<AiDataReportEntity>lambdaUpdate()
				.eq(AiDataReportEntity::getReportId, reportId)
				.eq(AiDataReportEntity::getTenantId, tenantId)
				.set(AiDataReportEntity::getGenerationStatus, AiDataReportStatusEnums.FAILED.getCode())
				.set(AiDataReportEntity::getErrorMessage, failureMessage(exception))
				.set(AiDataReportEntity::getUpdateTime, LocalDateTime.now()));
		}
		finally {
			TenantContextHolder.clear();
			if (previousTenantId != null) {
				TenantContextHolder.setTenantId(previousTenantId);
			}
		}
	}

	private String failureMessage(Exception exception) {
		String message = exception.getMessage();
		if (StrUtil.isBlank(message)) {
			return "报告生成失败，请稍后重试";
		}
		String normalized = message.toLowerCase();
		if (StrUtil.containsAny(normalized, "context length", "maximum context", "too many tokens",
				"token limit")) {
			return "所选数据量超过模型处理范围，请减少选择内容";
		}
		return StrUtil.sub(message, 0, 900);
	}
}
