package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.AiPosterDTO;
import com.shiwensoft.frame.aigc.entity.AiPosterEntity;
import com.shiwensoft.frame.aigc.mapper.AiPosterMapper;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.service.AiPosterService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import dev.langchain4j.model.chat.StreamingChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.AI_POSTER;

/**
 * AI海报模板服务实现类
 * <p>
 * 基于AI模型生成定制化海报内容 支持模板样式和二维码的融合生成 使用流式输出实现实时响应
 *
 * @author frame
 * @date 2025-04-04 14:25:49
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiPosterServiceImpl extends ServiceImpl<AiPosterMapper, AiPosterEntity> implements AiPosterService {

	/**
	 * 模型提供者 管理AI模型实例
	 */
	private final ModelProvider modelProvider;

	/**
	 * 生成AI海报
	 * <p>
	 * 根据模板样式和用户提示词生成海报 在海报内容前缀加模板CSS样式 支持二维码嵌入和自定义模型选择
	 * @param posterDTO 包含模板ID、提示词和二维码的请求参数
	 * @return 流式输出的海报内容
	 */
	@Override
	public Flux<AiMessageResultDTO> generatePoster(AiPosterDTO posterDTO) {
		AiPosterEntity posterEntity = baseMapper.selectById(Long.parseLong(posterDTO.getTemplateId()));
		Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> pair = modelProvider
			.getAiNoMemoryStreamAssistant(posterDTO.getModelName());

		// 判断二维码是否存在
		boolean hasQrCode = StrUtil.isNotBlank(posterDTO.getQrCode());

		return pair.getValue()
			.chat(PromptBuilder.render(AI_POSTER,
					Map.of(AiPosterEntity.Fields.templateStyle, posterEntity.getTemplateStyle(),
							AiPosterDTO.Fields.qrCode, hasQrCode ? posterDTO.getQrCode() : StrUtil.EMPTY,
							"hasQrCode", hasQrCode,
							AiPosterDTO.Fields.prompt, posterDTO.getPrompt())))
			.startWith(posterEntity.getTemplateCss())
			.map(AiMessageResultDTO::new);
	}

	/**
	 * 更新海报模板
	 * <p>
	 * 如果设置为默认模板，先取消其他模板的默认状态，确保只有一个默认模板
	 * @param entity 海报模板实体
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean updateById(AiPosterEntity entity) {
		// 如果设置为默认模板，先取消其他模板的默认状态
		if (YesNoEnum.YES.getCode().equals(entity.getIsDefault())) {
			this.update(Wrappers.<AiPosterEntity>lambdaUpdate()
				.set(AiPosterEntity::getIsDefault, YesNoEnum.NO.getCode())
				.eq(AiPosterEntity::getIsDefault, YesNoEnum.YES.getCode())
				.ne(AiPosterEntity::getId, entity.getId()));
		}
		return super.updateById(entity);
	}

	/**
	 * 获取默认海报模板
	 * @return 默认模板实体，若无则返回null
	 */
	@Override
	public AiPosterEntity getDefault() {
		return this.getOne(Wrappers.<AiPosterEntity>lambdaQuery()
			.eq(AiPosterEntity::getIsDefault, YesNoEnum.YES.getCode()));
	}

}
