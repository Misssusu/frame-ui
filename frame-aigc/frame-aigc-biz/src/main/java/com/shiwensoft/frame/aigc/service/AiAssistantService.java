package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiSuggestionFieldResultDTO;
import dev.langchain4j.service.*;

/**
 * AI 助手服务接口
 * <p>
 * 基于 LangChain4j AiServices 构建的 AI 对话服务，提供：
 * <ul>
 *     <li>带会话记忆的多轮对话</li>
 *     <li>无状态单次对话</li>
 *     <li>结构化输出（如数据库字段分析）</li>
 * </ul>
 *
 * @author frame
 * @date 2024/09/27
 * @see dev.langchain4j.service.AiServices
 */
public interface AiAssistantService {

    /**
     * 带会话记忆的 AI 对话
     * <p>
     * 支持上下文连续对话，适用于需要保持对话历史的场景
     *
     * @param memoryId    会话内存 ID，用于标识和保持对话上下文
     * @param userMessage 用户输入的消息内容
     * @return AI 生成的回复内容
     */
    String chat(@MemoryId String memoryId, @UserMessage String userMessage);

    /**
     * 带会话记忆的 AI 对话（返回完整结果）
     * <p>
     * 支持上下文连续对话，返回包含 Token 使用量等元信息的完整结果
     *
     * @param memoryId    会话内存 ID，用于标识和保持对话上下文
     * @param userMessage 用户输入的消息内容
     * @return AI 生成的回复结果，包含内容和 Token 使用量
     */
    Result<String> chatResult(@MemoryId String memoryId, @UserMessage String userMessage);

    /**
     * 带会话记忆和系统消息的 AI 对话
     * <p>
     * 支持自定义系统提示词，用于控制 AI 的角色和行为
     *
     * @param memoryId      会话内存 ID，用于标识和保持对话上下文
     * @param systemMessage 系统消息内容，用于设定 AI 角色
     * @param userMessage   用户输入的消息内容
     * @return AI 生成的回复内容
     */
    @SystemMessage("{{systemMessage}}")
    String chat(@MemoryId String memoryId, @V("systemMessage") String systemMessage, @UserMessage String userMessage);

    /**
     * 带会话记忆和系统消息的 AI 对话（返回完整结果）
     * <p>
     * 支持自定义系统提示词，返回包含 Token 使用量等元信息的完整结果
     *
     * @param memoryId      会话内存 ID，用于标识和保持对话上下文
     * @param systemMessage 系统消息内容，用于设定 AI 角色
     * @param userMessage   用户输入的消息内容
     * @return AI 生成的回复结果，包含内容和 Token 使用量
     */
    @SystemMessage("{{systemMessage}}")
    Result<String> chatResult(@MemoryId String memoryId, @V("systemMessage") String systemMessage, @UserMessage String userMessage);

    /**
     * 无状态 AI 对话
     * <p>
     * 单次对话，不保留历史记录，适用于独立问答场景
     *
     * @param userMessage 用户输入的消息内容
     * @return AI 生成的回复内容
     */
    String chat(@UserMessage String userMessage);

    /**
     * 智能评估数据库表字段
     * <p>
     * 根据字段名称、数据类型等信息，自动生成规范的中文注释
     *
     * @param text 包含数据库字段信息的文本内容
     * @return 字段评估建议结果，包含生成的注释等信息
     */
    @SystemMessage("""
            你是一位MySQL字段注释生成专家，能够根据数据库的字段名称、数据类型和已有注释，生成简洁明了且具有描述性的字段注释
            """)
    @UserMessage("提取关于数据库字段的信息 {{text}}")
    AiSuggestionFieldResultDTO assessTableField(@V("text") String text);

}
