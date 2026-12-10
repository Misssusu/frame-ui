package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiPromptTemplateOptimizeDTO;
import com.shiwensoft.frame.aigc.entity.AiPromptHistoryEntity;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;

import java.util.List;
import java.util.Map;

/**
 * AI提示词模板服务
 *
 * @author frame
 * @date 2025-12-13
 */
public interface AiPromptTemplateService extends IService<AiPromptTemplateEntity> {

	/**
	 * 根据编码获取模板（带缓存）
	 *
	 * @param code 模板编码
	 * @return 模板
	 */
	AiPromptTemplateEntity getByCode(String code);

	/**
	 * 更新模板（自动保存历史）
	 *
	 * @param entity            模板实体
	 * @param changeDescription 变更说明
	 * @return 是否成功
	 */
	boolean updateWithHistory(AiPromptTemplateEntity entity, String changeDescription);

	/**
	 * 获取版本历史
	 *
	 * @param code 模板编码
	 * @return 历史版本列表
	 */
	List<AiPromptHistoryEntity> listHistory(String code);

	/**
	 * 回滚到指定版本
	 *
	 * @param templateId        模板ID
	 * @param targetVersion     目标版本号
	 * @param changeDescription 回滚说明
	 * @return 是否成功
	 */
	boolean rollbackToVersion(Long templateId, Integer targetVersion, String changeDescription);

	/**
	 * 预览渲染结果
	 *
	 * @param content      模板内容
	 * @param templateType 模板类型
	 * @param params       渲染参数
	 * @return 渲染后的内容
	 */
	String preview(String content, String templateType, Map<String, Object> params);

	/**
	 * 优化提示词模板
	 * <p>
	 * 使用指定的AI模型优化模板内容，同时保护模板变量不被修改
	 *
	 * @param dto 包含模板内容、模型名和温度参数的请求对象
	 * @return 优化后的模板内容
	 */
	String optimizeTemplate(AiPromptTemplateOptimizeDTO dto);

	/**
	 * 校验模板语法
	 * <p>
	 * 根据模板类型（FreeMarker/StringTemplate）进行语法校验，
	 * 语法错误时抛出 CheckedException
	 *
	 * @param content      模板内容
	 * @param templateType 模板类型（FREEMARKER/STRING_TEMPLATE）
	 * @throws com.shiwensoft.frame.common.core.exception.CheckedException 语法错误时抛出
	 */
	void validateSyntax(String content, String templateType);
}
