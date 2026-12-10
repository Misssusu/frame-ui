package com.shiwensoft.frame.aigc.support.handler.core;

import cn.hutool.crypto.SecureUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import com.shiwensoft.frame.common.core.util.WebUtils;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.aigc.entity.AiBillEntity;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.service.AiBillService;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.listener.EmbeddingModelErrorContext;
import dev.langchain4j.model.embedding.listener.EmbeddingModelListener;
import dev.langchain4j.model.embedding.listener.EmbeddingModelRequestContext;
import dev.langchain4j.model.embedding.listener.EmbeddingModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.common.core.constant.CommonConstants.TENANT_ID;

/**
 * Embedding模型监听器
 * <p>
 * 实现 LangChain4j 的 EmbeddingModelListener 接口，用于监听和记录向量模型的请求和响应。
 * 主要功能包括：
 * 1. 记录用户请求信息（IP、User-Agent、用户名等）
 * 2. 计算和记录调用延迟
 * 3. 保存调用记录和账单信息
 * 4. 处理错误情况
 * </p>
 *
 * @author frame
 * @date 2026/02/04
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FrameEmbeddingModelListener implements EmbeddingModelListener {

    private static final String START_TIME_KEY = "startTimeMillis";
    private static final int MAX_INPUT_TEXT_LENGTH = 500;

    /**
     * 聊天记录服务，使用 @Lazy 注解避免循环依赖
     */
    @Lazy
    private final AiChatRecordService chatRecordService;

    /**
     * AI 账单服务，用于记录 Token 使用量
     */
    private final AiBillService aiBillService;

    /**
     * 请求 Embedding 之前的处理逻辑
     */
    @Override
    public void onRequest(EmbeddingModelRequestContext requestContext) {
        // 记录开始时间
        requestContext.attributes().put(START_TIME_KEY, System.currentTimeMillis());
        requestContext.attributes().put(TENANT_ID, TenantContextHolder.getTenantId());

        HttpServletRequest request = WebUtils.getRequest();
        if (Objects.isNull(request)) {
            return;
        }

        String ip = JakartaServletUtil.getClientIP(request);
        String ua = request.getHeader(HttpHeaders.USER_AGENT);
        requestContext.attributes().put(AiChatRecordEntity.Fields.userAgent, ua);
        requestContext.attributes().put(AiChatRecordEntity.Fields.ip, ip);

        FrameUser user = SecurityUtils.getUser();
        String username;
        if (Objects.nonNull(user)) {
            username = user.getUsername();
        } else {
            username = SecureUtil.md5((ip + ua));
        }
        requestContext.attributes().put(AiChatRecordEntity.Fields.username, username);
    }

    /**
     * 处理 Embedding 响应的逻辑
     */
    @Override
    public void onResponse(EmbeddingModelResponseContext responseContext) {
        // 计算延迟
        Long startTime = (Long) responseContext.attributes().get(START_TIME_KEY);
        if (Objects.nonNull(startTime)) {
            long useTime = System.currentTimeMillis() - startTime;
            responseContext.attributes().put(AiChatRecordEntity.Fields.useTime, useTime);
        }

        // 获取模型名称（从 embeddingModel 的类名中提取）
        String modelName = responseContext.embeddingModel().getClass().getSimpleName();
        responseContext.attributes().put(AiChatRecordEntity.Fields.modelName, modelName);
        responseContext.attributes().put(AiBillEntity.Fields.model, modelName);

        // 获取 Token 使用量并保存账单
        TokenUsage tokenUsage = responseContext.response().tokenUsage();
        if (Objects.nonNull(tokenUsage)) {
            aiBillService.saveBill(responseContext.attributes(), tokenUsage);
        }

        // 构建输入文本摘要
        String inputText = buildInputTextSummary(responseContext.textSegments());

        // 保存记录
        chatRecordService.saveEmbeddingRecord(responseContext.attributes(), inputText, true);
    }

    /**
     * 处理 Embedding 调用出错的情况
     */
    @Override
    public void onError(EmbeddingModelErrorContext errorContext) {
        log.error("Embedding model error: {}", errorContext.error().getMessage(), errorContext.error());

        // 计算延迟
        Long startTime = (Long) errorContext.attributes().get(START_TIME_KEY);
        if (Objects.nonNull(startTime)) {
            long useTime = System.currentTimeMillis() - startTime;
            errorContext.attributes().put(AiChatRecordEntity.Fields.useTime, useTime);
        }

        // 构建输入文本摘要
        String inputText = buildInputTextSummary(errorContext.textSegments());

        // 保存错误记录
        chatRecordService.saveEmbeddingRecord(errorContext.attributes(),
                inputText + " [Error: " + errorContext.error().getMessage() + "]", false);
    }

    /**
     * 构建输入文本摘要
     */
    private String buildInputTextSummary(List<TextSegment> textSegments) {
        if (textSegments == null || textSegments.isEmpty()) {
            return "";
        }

        String combined = textSegments.stream()
                .map(TextSegment::text)
                .collect(Collectors.joining("\n"));

        if (combined.length() > MAX_INPUT_TEXT_LENGTH) {
            return combined.substring(0, MAX_INPUT_TEXT_LENGTH) + "...";
        }
        return combined;
    }
}
