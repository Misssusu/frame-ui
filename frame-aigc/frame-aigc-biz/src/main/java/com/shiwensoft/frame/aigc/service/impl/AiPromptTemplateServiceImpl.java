package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.constant.ChangeTypeEnum;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.dto.AiPromptTemplateOptimizeDTO;
import com.shiwensoft.frame.aigc.entity.AiPromptHistoryEntity;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.mapper.AiPromptHistoryMapper;
import com.shiwensoft.frame.aigc.mapper.AiPromptTemplateMapper;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import freemarker.template.Configuration;
import freemarker.template.Template;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

/**
 * AI提示词模板服务实现
 *
 * @author lucent
 * @date 2025-11-16 22:48:20
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiPromptTemplateServiceImpl extends ServiceImpl<AiPromptTemplateMapper, AiPromptTemplateEntity> implements AiPromptTemplateService {

    /**
     * FreeMarker 配置单例（线程安全，用于语法校验和预览）
     */
    private static final Configuration FREEMARKER_CONFIG;

    static {
        FREEMARKER_CONFIG = new Configuration(Configuration.VERSION_2_3_32);
        FREEMARKER_CONFIG.setDefaultEncoding("UTF-8");
        // 安全沙箱：禁用 ?new / ?api，阻断 SSTI → RCE
        FreeMarkerKit.harden(FREEMARKER_CONFIG);
    }

    private final AiPromptHistoryMapper historyMapper;
    private final ModelProvider modelProvider;
    private final AipptPromptContract aipptPromptContract;

    @Override
    @Cacheable(value = "prompt:template", key = "#code", unless = "#result == null")
    public AiPromptTemplateEntity getByCode(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        return this.getOne(Wrappers.<AiPromptTemplateEntity>lambdaQuery().eq(AiPromptTemplateEntity::getCode, code).eq(AiPromptTemplateEntity::getStatus, YesNoEnum.YES.getCode()).last("limit 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "prompt:template", key = "#entity.code")
    public boolean updateWithHistory(AiPromptTemplateEntity entity, String changeDescription) {
        // 1. 获取旧版本
        AiPromptTemplateEntity old = this.getById(entity.getId());
        if (old == null) {
            throw new CheckedException("提示词模板不存在");
        }

        // PPT 提示词按变量契约校验，防止改丢必需占位符后生成失败
        String effectiveType = StrUtil.blankToDefault(entity.getTemplateType(), old.getTemplateType());
        String effectiveContent = StrUtil.isNotBlank(entity.getContent()) ? entity.getContent() : old.getContent();
        aipptPromptContract.validate(old.getCode(), effectiveType, effectiveContent);

        // 2. 保存历史版本
        AiPromptHistoryEntity history = new AiPromptHistoryEntity();
        history.setTemplateId(old.getId());
        history.setCode(old.getCode());
        history.setContent(old.getContent());
        history.setVersion(old.getVersion());
        history.setChangeType(ChangeTypeEnum.UPDATE.getCode());
        history.setChangeDescription(changeDescription != null ? changeDescription : "更新提示词内容");
        historyMapper.insert(history);

        // 3. 更新主表（版本号+1）
        entity.setVersion(old.getVersion() + 1);
        return this.updateById(entity);
    }

    @Override
    public List<AiPromptHistoryEntity> listHistory(String code) {
        return historyMapper.selectList(Wrappers.<AiPromptHistoryEntity>lambdaQuery().eq(AiPromptHistoryEntity::getCode, code).orderByDesc(AiPromptHistoryEntity::getVersion));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "prompt:template", allEntries = true)
    public boolean rollbackToVersion(Long templateId, Integer targetVersion, String changeDescription) {
        // 1. 查找目标版本
        AiPromptTemplateEntity current = this.getById(templateId);
        if (current == null) {
            throw new CheckedException("提示词模板不存在");
        }

        AiPromptHistoryEntity targetHistory = historyMapper.selectOne(Wrappers.<AiPromptHistoryEntity>lambdaQuery().eq(AiPromptHistoryEntity::getTemplateId, templateId).eq(AiPromptHistoryEntity::getVersion, targetVersion).last("limit 1"));

        if (targetHistory == null) {
            throw new CheckedException("目标版本不存在: " + targetVersion);
        }

        // PPT 提示词回滚前按变量契约校验目标版本内容
        aipptPromptContract.validate(current.getCode(), current.getTemplateType(), targetHistory.getContent());

        // 2. 保存当前版本到历史
        AiPromptHistoryEntity history = new AiPromptHistoryEntity();
        history.setTemplateId(current.getId());
        history.setCode(current.getCode());
        history.setContent(current.getContent());
        history.setVersion(current.getVersion());
        history.setChangeType(ChangeTypeEnum.ROLLBACK.getCode());
        history.setChangeDescription(changeDescription != null ? changeDescription : "回滚到版本 " + targetVersion);
        historyMapper.insert(history);

        // 3. 回滚内容（版本号+1）
        current.setContent(targetHistory.getContent());
        current.setVersion(current.getVersion() + 1);
        return this.updateById(current);
    }

    @Override
    public String preview(String content, String templateType, Map<String, Object> params) {
        try {
            if (TemplateTypeEnum.FREEMARKER.getCode().equals(templateType)) {
                return renderFreeMarker(content, params);
            } else {
                return renderStringTemplate(content, params);
            }
        } catch (Exception e) {
            log.error("提示词预览失败: {}", e.getMessage(), e);
            throw new CheckedException("提示词预览失败: " + e.getMessage());
        }
    }

    /**
     * FreeMarker 渲染
     */
    private String renderFreeMarker(String content, Map<String, Object> params) throws Exception {
        // 渲染前关键字过滤（纵深防御）
        FreeMarkerKit.checkTemplateSecurity(content);
        Template template = new Template("preview", new StringReader(content), FREEMARKER_CONFIG);
        StringWriter writer = new StringWriter();
        template.process(params, writer);
        return writer.toString();
    }

    /**
     * StringTemplate 渲染
     */
    private String renderStringTemplate(String content, Map<String, Object> params) {
        return PromptBuilder.renderString(content, params);
    }

    @Override
    public String optimizeTemplate(AiPromptTemplateOptimizeDTO dto) {
        Pair<ChatModel, AiAssistantService> aiAssistant = modelProvider.getAiAssistant(dto.getModelName());

        ChatRequest chatRequest = ChatRequest.builder().temperature(dto.getTemperature()).messages(SystemMessage.systemMessage(dto.getSystemPrompt()), UserMessage.from(dto.getContent())).build();

        ChatResponse chatResponse = aiAssistant.getKey().chat(chatRequest);
        return chatResponse.aiMessage().text();
    }

    @Override
    public void validateSyntax(String content, String templateType) {
        if (StrUtil.isBlank(content)) {
            return;
        }

        try {
            if (TemplateTypeEnum.FREEMARKER.getCode().equals(templateType)) {
                // 保存 / 修改前的安全校验：拦截含反射、命令执行关键字的 FreeMarker 模板
                FreeMarkerKit.checkTemplateSecurity(content);
                // FreeMarker 语法校验：尝试解析模板（使用单例配置）
                new Template("syntax-check", new StringReader(content), FREEMARKER_CONFIG);
            } else {
                // StringTemplate 语法校验：尝试创建模板
                org.springframework.ai.chat.prompt.PromptTemplate.builder().template(content).build();
            }
        } catch (freemarker.core.ParseException e) {
            // FreeMarker 解析错误，提取关键信息
            log.debug("FreeMarker 模板语法错误: {}", e.getMessage());
            throw new CheckedException("FreeMarker 模板语法错误: " + extractErrorMessage(e.getMessage()));
        } catch (IllegalArgumentException e) {
            // StringTemplate 通常抛出 IllegalArgumentException
            log.debug("StringTemplate 模板语法错误: {}", e.getMessage());
            throw new CheckedException("StringTemplate 模板语法错误: " + e.getMessage());
        } catch (Exception e) {
            log.debug("模板语法校验失败: {}", e.getMessage());
            throw new CheckedException("模板语法错误: " + e.getMessage());
        }
    }

    /**
     * 提取错误消息的关键部分
     */
    private String extractErrorMessage(String message) {
        // FreeMarker 错误信息通常包含很长的堆栈，只保留第一行
        if (message != null && message.contains("\n")) {
            return message.substring(0, message.indexOf("\n"));
        }
        return message;
    }

}
