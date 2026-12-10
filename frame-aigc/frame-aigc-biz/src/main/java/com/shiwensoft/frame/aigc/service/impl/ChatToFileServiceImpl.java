package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.EmbedBizTypeEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.QueryIntent;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.service.ChatToFileService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.provider.QueryIntentClassifier;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;
import com.shiwensoft.frame.aigc.support.util.ChatFileContext;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModelName;
import dev.langchain4j.model.openai.OpenAiTokenCountEstimator;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.CHAT_TO_FILE_SUMMARY_USER;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.KNOWLEDGE_USER;
import static com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider.TEMP_ID;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * Chat to File 服务实现
 *
 * @author frame
 * @date 2026/04/09
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatToFileServiceImpl implements ChatToFileService {

    private static final String QA_EMPTY_DESC = "未找到相关的答案";

    private static final String SUMMARY_EMPTY_DESC = "文档内容尚未完成解析";

    private static final String SUMMARY_TRUNCATED_DESC = "已知信息是截断后的前部内容，请在回答中明确说明可能未覆盖全文。";

    private static final String SUMMARY_COMPLETE_DESC = "已知信息为当前可用的完整文档内容。";

    private static final TextDocumentParser TEXT_DOCUMENT_PARSER = new TextDocumentParser();

    private static final ApachePoiDocumentParser APACHE_POI_DOCUMENT_PARSER = new ApachePoiDocumentParser();

    private final AiKnowledgeProperties knowledgeProperties;

    private final ModelProvider modelProvider;

    private final QueryIntentClassifier queryIntentClassifier;

    private final RemoteFileService remoteFileService;

    @Override
    public Flux<AiMessageResultDTO> chatFile(ChatMessageDTO chatMessageDTO) {
        if (chatMessageDTO.getExtDetails() == null || CollUtil.isEmpty(chatMessageDTO.getExtDetails().getFiles())) {
            return Flux.just(new AiMessageResultDTO("请先上传文件"));
        }

        QueryIntent queryIntent = queryIntentClassifier.classify(chatMessageDTO.getContent());
        ChatFileContext context = buildContext(chatMessageDTO, queryIntent);
        if (!context.hasContent()) {
            return Flux.just(new AiMessageResultDTO(context.getEmptyDesc()));
        }

        // 精准问答依赖会话记忆，便于承接追问；全文总结则走无记忆模型，避免把总结内容写回会话。
        if (QueryIntent.PRECISE_QA == queryIntent) {
            AiStreamAssistantService streamAssistantService = modelProvider
                    .getAiStreamAssistant(chatMessageDTO.getModelName())
                    .getValue();
            return streamAssistantService.chat(chatMessageDTO.getConversationId(),
                    buildUserPrompt(chatMessageDTO, context)).map(AiMessageResultDTO::new);
        } else {
            AiNoMemoryStreamAssistantService streamAssistantService = modelProvider
                    .getAiNoMemoryStreamAssistant(chatMessageDTO.getModelName())
                    .getValue();
            return streamAssistantService.chat(
                    buildUserPrompt(chatMessageDTO, context)).map(AiMessageResultDTO::new);
        }
    }

    @Override
    public Flux<AiMessageResultDTO> chatImage(ChatMessageDTO chatMessageDTO) {
        StreamingChatModel visionModel = modelProvider.getAiVisionStreamAssistant(chatMessageDTO.getModelName()).getKey();

        List<Content> contentList = new ArrayList<>();
        contentList.add(TextContent.from(chatMessageDTO.getContent()));
        for (ChatMessageDTO.FileDTO image : chatMessageDTO.getExtDetails().getImages()) {
            try (Response response = remoteFileService.getFile(image.getName());
                 InputStream inputStream = response.body().asInputStream()) {
                String imageBase64 = Base64.getEncoder().encodeToString(inputStream.readAllBytes());
                contentList.add(ImageContent.from(imageBase64, MediaType.IMAGE_PNG_VALUE));
            } catch (Exception error) {
                return Flux.error(error);
            }
        }

        ChatRequest chatRequest = ChatRequest.builder().messages(UserMessage.from(contentList)).build();
        return Flux.create(sink -> {
            sink.onDispose(() -> log.debug("Vision stream cancelled for conversation: {}",
                    chatMessageDTO.getConversationId()));

            visionModel.chat(chatRequest, new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                    sink.next(new AiMessageResultDTO(partialResponse));
                }

                @Override
                public void onCompleteResponse(ChatResponse completeResponse) {
                    sink.complete();
                }

                @Override
                public void onError(Throwable error) {
                    log.error("Error in vision chat for conversation {}: {}", chatMessageDTO.getConversationId(),
                            error.getMessage(), error);
                    sink.error(error);
                }
            });
        });
    }

    private ChatFileContext buildContext(ChatMessageDTO chatMessageDTO, QueryIntent queryIntent) {
        if (QueryIntent.PRECISE_QA == queryIntent) {
            return buildQaContext(chatMessageDTO);
        }
        return buildGlobalSummaryContext(chatMessageDTO);
    }

    /**
     * 精准问答场景只保留相关切片，避免把无关上下文一并交给模型。
     */
    private ChatFileContext buildQaContext(ChatMessageDTO chatMessageDTO) {
        List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>();
        List<ChatMessageDTO.FileDTO> files = limitFiles(chatMessageDTO.getExtDetails().getFiles());

        for (ChatMessageDTO.FileDTO file : files) {
            EmbeddingSearchResult<TextSegment> searchResult = SimpleEmbeddingProvider.search(chatMessageDTO.getContent(),
                    metadataKey(TEMP_ID).isEqualTo(SecureUtil.md5(file.getName())),
                    metadataKey(EmbedBizTypeEnums.Fields.type).isEqualTo(EmbedBizTypeEnums.CHAT2FILE.getType()));
            if (searchResult == null || CollUtil.isEmpty(searchResult.matches())) {
                continue;
            }
            matches.addAll(searchResult.matches());
        }

        if (CollUtil.isEmpty(matches)) {
            return emptyContext(QueryIntent.PRECISE_QA, QA_EMPTY_DESC);
        }

        String content = matches.stream()
                .sorted(Comparator.comparing(EmbeddingMatch<TextSegment>::score).reversed())
                .map(match -> match.embedded().text())
                .filter(StrUtil::isNotBlank)
                .distinct()
                .collect(Collectors.joining(StrUtil.CRLF));

        if (StrUtil.isBlank(content)) {
            return emptyContext(QueryIntent.PRECISE_QA, QA_EMPTY_DESC);
        }

        return ChatFileContext.builder()
                .intent(QueryIntent.PRECISE_QA)
                .content(content)
                .emptyDesc(QA_EMPTY_DESC)
                .build();
    }

    @SneakyThrows
    private ChatFileContext buildGlobalSummaryContext(ChatMessageDTO chatMessageDTO) {
        int maxContextChars = Math.max(knowledgeProperties.getChatToFile().getGlobalSummary().getMaxContextChars(), 1);
        List<ChatMessageDTO.FileDTO> files = limitFiles(chatMessageDTO.getExtDetails().getFiles());
        StringBuilder contextBuilder = new StringBuilder();
        boolean truncated = false;

        for (ChatMessageDTO.FileDTO file : files) {
            try (Response response = remoteFileService.getFile(file.getName());
                 InputStream inputStream = response.body().asInputStream()) {
                Document textDocument = parseDocument(file.getName(), inputStream);
                // 总结场景优先保留前序内容，一旦达到上限就停止继续拼接后续文件。
                if (!appendDocumentContent(contextBuilder, textDocument, maxContextChars)) {
                    truncated = true;
                    break;
                }
            }
        }

        if (contextBuilder.isEmpty()) {
            return emptyContext(QueryIntent.GLOBAL_SUMMARY, SUMMARY_EMPTY_DESC);
        }

        return ChatFileContext.builder()
                .intent(QueryIntent.GLOBAL_SUMMARY)
                .content(contextBuilder.toString())
                .truncated(truncated)
                .emptyDesc(SUMMARY_EMPTY_DESC)
                .build();
    }

    /**
     * 全局总结场景按文件原始内容顺序拼接，直到达到上下文上限。
     *
     * @return true 表示全部追加完成，false 表示已触发截断
     */
    private boolean appendDocumentContent(StringBuilder contextBuilder, Document textDocument, int maxContextChars) {
        for (TextSegment segment : createDocumentSplitter().split(textDocument)) {
            String text = segment.text();
            if (StrUtil.isBlank(text)) {
                continue;
            }
            if (!contextBuilder.isEmpty() && !appendWithLimit(contextBuilder, StrUtil.CRLF, maxContextChars)) {
                return false;
            }
            if (!appendWithLimit(contextBuilder, text, maxContextChars)) {
                return false;
            }
        }
        return true;
    }

    private Document parseDocument(String fileName, InputStream inputStream) {
        String extName = FileUtil.extName(fileName);
        if (FileTypeEnums.TXT.getType().equalsIgnoreCase(extName)) {
            return TEXT_DOCUMENT_PARSER.parse(inputStream);
        }
        return APACHE_POI_DOCUMENT_PARSER.parse(inputStream);
    }

    private DocumentSplitter createDocumentSplitter() {
        return DocumentSplitters.recursive(knowledgeProperties.getInMemorySearch().getMaxSegmentSizeInChars(),
                knowledgeProperties.getInMemorySearch().getMaxOverlapSizeInChars(),
                new OpenAiTokenCountEstimator(OpenAiChatModelName.GPT_6_1_TERRA));
    }

    private List<ChatMessageDTO.FileDTO> limitFiles(List<ChatMessageDTO.FileDTO> files) {
        if (CollUtil.isEmpty(files)) {
            return List.of();
        }
        int maxFiles = Math.max(knowledgeProperties.getChatToFile().getMaxFiles(), 1);
        if (files.size() <= maxFiles) {
            return List.copyOf(files);
        }
        return new ArrayList<>(files.subList(0, maxFiles));
    }

    /**
     * 在不超过总长度限制的前提下追加文本，必要时只保留允许长度的前缀。
     * 返回 false 表示本次追加后已到达上限，调用方应停止继续拼接后续内容。
     */
    private boolean appendWithLimit(StringBuilder builder, String value, int maxLength) {
        int remain = maxLength - builder.length();
        if (remain <= 0) {
            return false;
        }
        if (value.length() <= remain) {
            builder.append(value);
            return true;
        }
        builder.append(StrUtil.subPre(value, remain));
        return false;
    }

    private ChatFileContext emptyContext(QueryIntent queryIntent, String emptyDesc) {
        return ChatFileContext.builder()
                .intent(queryIntent)
                .content(StrUtil.EMPTY)
                .emptyDesc(emptyDesc)
                .build();
    }

    private String buildUserPrompt(ChatMessageDTO chatMessageDTO, ChatFileContext context) {
        if (QueryIntent.PRECISE_QA == context.getIntent()) {
            return PromptBuilder.render(KNOWLEDGE_USER,
                    Map.of("contents", context.getContent(), "userMessage", chatMessageDTO.getContent(), "emptyDesc",
                            context.getEmptyDesc(), systemTime, DateUtil.now()));
        }

        return PromptBuilder.render(CHAT_TO_FILE_SUMMARY_USER,
                Map.of("contents", context.getContent(), "userMessage", chatMessageDTO.getContent(), "emptyDesc",
                        context.getEmptyDesc(), "truncatedDesc",
                        context.isTruncated() ? SUMMARY_TRUNCATED_DESC : SUMMARY_COMPLETE_DESC));
    }

}
