package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.entity.AipptTemplateEntity;
import com.shiwensoft.frame.aigc.mapper.AipptTemplateMapper;
import com.shiwensoft.frame.aigc.service.AipptTemplateService;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.vo.AipptTemplateManifestVO;
import com.shiwensoft.frame.aigc.vo.AipptTemplateVO;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * AI 演示文稿内置模板只读服务。
 */
@Service
@RequiredArgsConstructor
public class AipptTemplateServiceImpl implements AipptTemplateService {

	private static final String ENABLED = "1";

	private final AipptTemplateMapper templateMapper;

	private final ObjectMapper objectMapper;

	@Override
	public List<AipptTemplateVO> listEnabled() {
		return templateMapper.selectList(Wrappers.<AipptTemplateEntity>lambdaQuery()
			.eq(AipptTemplateEntity::getStatus, ENABLED)
			.eq(AipptTemplateEntity::getDelFlag, CommonConstants.STATUS_NORMAL)
			.orderByAsc(AipptTemplateEntity::getSortOrder)
			.orderByAsc(AipptTemplateEntity::getId))
			.stream()
			.filter(template -> ENABLED.equals(template.getStatus()))
			.filter(template -> CommonConstants.STATUS_NORMAL.equals(template.getDelFlag()))
			.filter(this::isComplete)
			.sorted(Comparator.comparing(AipptTemplateEntity::getSortOrder).thenComparing(AipptTemplateEntity::getId))
			.map(this::toVo)
			.toList();
	}

	@Override
	public AipptTemplateVO getEnabled(Long id) {
		AipptTemplateEntity template = templateMapper.selectOne(Wrappers.<AipptTemplateEntity>lambdaQuery()
			.eq(AipptTemplateEntity::getId, id)
			.eq(AipptTemplateEntity::getStatus, ENABLED)
			.eq(AipptTemplateEntity::getDelFlag, CommonConstants.STATUS_NORMAL));
		if (template == null || !isComplete(template)) {
			throw new AipptNotFoundException("演示文稿模板不存在或未启用");
		}
		return toVo(template);
	}

	private boolean isComplete(AipptTemplateEntity template) {
		if (!(StrUtil.isNotBlank(template.getFileUrl()) && StrUtil.isNotBlank(template.getChecksum())
				&& StrUtil.isNotBlank(template.getManifestJson()) && template.getTemplateVersion() != null
				&& template.getTemplateVersion() > 0 && template.getLayoutCount() != null
				&& template.getLayoutCount() == AipptConstants.TEMPLATE_LAYOUT_COUNT)) {
			return false;
		}
		try {
			AipptTemplateManifestVO manifest = objectMapper.readValue(template.getManifestJson(),
					AipptTemplateManifestVO.class);
			return Objects.equals(manifest.getSchemaVersion(), 2) && manifest.getLayouts() != null
					&& manifest.getLayouts().size() == template.getLayoutCount();
		}
		catch (JsonProcessingException exception) {
			return false;
		}
	}

	private AipptTemplateVO toVo(AipptTemplateEntity template) {
		AipptTemplateVO vo = new AipptTemplateVO();
		BeanUtil.copyProperties(template, vo);
		if (StrUtil.isNotBlank(template.getManifestJson())) {
			try {
				vo.setManifest(objectMapper.readValue(template.getManifestJson(), AipptTemplateManifestVO.class));
			}
			catch (JsonProcessingException exception) {
				throw new AipptDataException("演示文稿模板版式清单数据格式无效，模板ID：" + template.getId(), exception);
			}
		}
		return vo;
	}

}
