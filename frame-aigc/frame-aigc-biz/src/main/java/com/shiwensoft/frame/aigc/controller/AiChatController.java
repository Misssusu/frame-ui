package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AiGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioSessionDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioStartDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiDashscopeAssistantService;
import com.shiwensoft.frame.aigc.service.AiChartGenerateService;
import com.shiwensoft.frame.aigc.service.AiGenerateService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.Inner;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.List;

import static com.shiwensoft.frame.aigc.constant.AiChatConstants.END_MSG;

/**
 * AI聊天控制器 提供AI聊天相关功能接口，包括会话创建、消息流处理、文本/音频生成、图表生成等功能
 *
 * @author frame
 * @date 2024/3/15
 */
@Slf4j
@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
public class AiChatController {

    /**
     * 聊天服务，处理聊天相关的业务逻辑
     */
    private final ChatService chatService;

    /**
     * AI生成服务，处理文本、音频等内容生成
     */
    private final AiGenerateService generateService;

    /**
     * DashScope 特殊模型服务
     */
    private final AiDashscopeAssistantService aiDashscopeAssistantService;

    /**
     * AI图表生成服务，处理图表类内容的生成
     */
    private final AiChartGenerateService chartGenerateService;

    /**
     * AI相似问题生成服务，处理AI问数相似问题异步生成和查询
     */
    private final AiSimilarQuestionGenerateService similarQuestionGenerateService;

    /**
     * 创建公开的聊天连接 保存客户端的连接参数，返回连接标识用于后续的SSE消息推送
     *
     * @param chatMessageDTO 聊天消息内容，包含用户输入、会话ID等信息
     * @return 连接标识符
     */
    @Inner(value = false)
    @PostMapping("/create")
    public R<String> createPublicConnection(@Valid @RequestBody ChatMessageDTO chatMessageDTO) {
        return chatService.saveConnectionParams(chatMessageDTO);
    }

    /**
     * 获取SSE消息流 实际调用大模型并通过SSE方式返回消息流 需要先调用createPublicConnection接口获取消息键值
     *
     * @param key 消息键值，通过createPublicConnection接口获取
     * @return AI响应消息流；建流或上游流异常时依次发送错误消息和 {@code END_MSG}（{@code [DONE]}）结束帧，
     * 正常完成响应流，不再向 WebFlux 传播已处理的上游异常
     */
    @Inner(value = false)
    @RequestMapping(method = {RequestMethod.POST, RequestMethod.GET}
            , value = "/msg/list", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<AiMessageResultDTO> msg(@RequestParam Long key) {
        Flux<AiMessageResultDTO> result;
        try {
            result = chatService.chatList(key);
        } catch (Exception e) {
            result = Flux.error(e);
        }
        // 同时处理建流异常和订阅后的异步异常，保证 SSE 以约定的结束帧收尾。
        return result.onErrorResume(e -> {
            log.error("chat error", e);
            return Flux.just(new AiMessageResultDTO(e.getMessage())).concatWithValues(new AiMessageResultDTO(END_MSG));
        });
    }

    /**
     * 删除会话 清除指定会话ID的内存数据和相关记录
     *
     * @param id 会话ID
     * @return 删除结果
     */
    @Inner(value = false)
    @DeleteMapping("/conversation/{id}")
    public R deleteConversation(@PathVariable String id) {
        return R.ok(chatService.clearMemory(id));
    }

    /**
     * 生成文本内容 根据用户输入的提示词生成对应的文本内容
     *
     * @param generateDTO 生成请求参数，包含提示词、模型等信息
     * @return 生成的文本内容
     */
    @PostMapping("/generate/text")
    public R<String> generateText(@RequestBody AiGenerateDTO generateDTO) {
        return R.ok(generateService.generateText(generateDTO));
    }

    /**
     * 音频转文本 将上传的音频文件转换为文本内容（语音识别）
     *
     * @param fileData 音频文件的字节数组
     * @return 识别出的文本内容
     */
    @PostMapping("/audio")
    @SneakyThrows
    public R<String> generateTextByAudio(@RequestParam(required = false) String modelName,
                                         @RequestParam(required = false) String provider,
                                         @RequestBody byte[] fileData) {
        return R.ok(generateService.generateTextByAudio(fileData, modelName, provider));
    }

    /**
     * 创建实时语音识别会话
     *
     * @param request 会话创建请求
     * @return 会话信息
     */
    @PostMapping("/audio/realtime/start")
    public R<AiRealtimeAudioSessionDTO> startRealtimeAudio(@RequestBody AiRealtimeAudioStartDTO request) {
        return R.ok(aiDashscopeAssistantService.startRealtimeAudioSession(request));
    }

    /**
     * 追加实时语音分片
     *
     * @param sessionId 会话ID
     * @param request 音频分片
     * @return 操作结果
     */
    @PostMapping("/audio/realtime/{sessionId}/append")
    public R<?> appendRealtimeAudio(@PathVariable String sessionId,
                                    @RequestBody AiRealtimeAudioAppendDTO request) {
        aiDashscopeAssistantService.appendRealtimeAudioChunk(sessionId, request);
        return R.ok();
    }

    /**
     * 订阅实时语音识别事件
     *
     * @param sessionId 会话ID
     * @return SSE 事件流
     */
    @GetMapping(value = "/audio/realtime/{sessionId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> realtimeAudioEvents(@PathVariable String sessionId) {
        return aiDashscopeAssistantService.subscribeRealtimeAudioEvents(sessionId);
    }

    /**
     * 结束实时语音识别会话
     *
     * @param sessionId 会话ID
     * @return 操作结果
     */
    @DeleteMapping("/audio/realtime/{sessionId}")
    public R<?> stopRealtimeAudio(@PathVariable String sessionId) {
        aiDashscopeAssistantService.stopRealtimeAudioSession(sessionId);
        return R.ok();
    }

    /**
     * 创建实时语音合成会话
     *
     * @param request 会话创建请求
     * @return 会话信息
     */
    @PostMapping("/audio/tts/realtime/start")
    public R<AiRealtimeAudioSessionDTO> startRealtimeTts(@RequestBody AiRealtimeTtsStartDTO request) {
        return R.ok(aiDashscopeAssistantService.startRealtimeTtsSession(request));
    }

    /**
     * 追加待合成文本分片
     *
     * @param sessionId 会话ID
     * @param request 文本分片
     * @return 操作结果
     */
    @PostMapping("/audio/tts/realtime/{sessionId}/append")
    public R<?> appendRealtimeTts(@PathVariable String sessionId,
                                  @RequestBody AiRealtimeTtsAppendDTO request) {
        aiDashscopeAssistantService.appendRealtimeTtsText(sessionId, request);
        return R.ok();
    }

    /**
     * 订阅实时语音合成事件
     *
     * @param sessionId 会话ID
     * @return SSE 事件流
     */
    @GetMapping(value = "/audio/tts/realtime/{sessionId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> realtimeTtsEvents(@PathVariable String sessionId) {
        return aiDashscopeAssistantService.subscribeRealtimeTtsEvents(sessionId);
    }

    /**
     * 结束实时语音合成会话
     *
     * @param sessionId 会话ID
     * @return 操作结果
     */
    @DeleteMapping("/audio/tts/realtime/{sessionId}")
    public R<?> stopRealtimeTts(@PathVariable String sessionId) {
        aiDashscopeAssistantService.stopRealtimeTtsSession(sessionId);
        return R.ok();
    }

    /**
     * 文本转音频 将文本内容转换为语音音频文件（TTS文本转语音）
     *
     * @param generateDTO 生成请求参数，包含需要转换的文本内容
     * @return 音频文件的访问路径
     * @throws IOException IO异常
     */
    @PostMapping("/generate/tts")
    public R<String> generateAudioByText(@RequestBody AiGenerateDTO generateDTO) throws IOException {
        return R.ok(generateService.generateAudioByText(generateDTO.getPrompt()));
    }

    /**
     * 获取图表数据 根据图表ID获取已生成的图表数据和配置信息
     *
     * @param chartId 图表唯一标识符
     * @return 图表的JSON数据
     */
    @GetMapping("/generate/chart/{chartId}")
    public R<String> getChart(@PathVariable String chartId) {
        return R.ok(chartGenerateService.getChart(chartId));
    }

    /**
     * 获取相似问题 根据消息ID获取已生成的相似问题列表
     *
     * @param messageKey 消息唯一标识
     * @return 相似问题列表，未生成完成时data为null
     */
    @GetMapping("/generate/similar/{messageKey}")
    public R<List<String>> getSimilarQuestions(@PathVariable String messageKey) {
        return R.ok(similarQuestionGenerateService.getSimilarQuestions(messageKey));
    }

}
