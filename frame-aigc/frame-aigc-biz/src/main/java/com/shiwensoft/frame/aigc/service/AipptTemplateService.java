package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.vo.AipptTemplateVO;

import java.util.List;

/**
 * AI 演示文稿平台模板服务。
 */
public interface AipptTemplateService {

	List<AipptTemplateVO> listEnabled();

	AipptTemplateVO getEnabled(Long id);

}
