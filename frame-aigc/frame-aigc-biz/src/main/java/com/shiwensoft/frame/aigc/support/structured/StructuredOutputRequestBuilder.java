package com.shiwensoft.frame.aigc.support.structured;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.internal.JsonSchemaElementJsonUtils;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.json.JsonAnyOfSchema;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonNullSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static dev.langchain4j.data.message.SystemMessage.systemMessage;
import static dev.langchain4j.data.message.UserMessage.userMessage;
import static dev.langchain4j.model.chat.request.ResponseFormatType.JSON;

/**
 * 结构化输出聊天请求构建器。
 * <p>
 * 原生 JSON Schema 模型使用响应格式约束，其他模型通过提示词接收同一份业务 Schema。
 */
@Component
@RequiredArgsConstructor
public class StructuredOutputRequestBuilder {

	private final PromptBuilder promptBuilder;

	private final ObjectMapper objectMapper;

	/**
	 * 构建结构化输出请求。
	 * @param format 模型 JSON 输出格式
	 * @param systemPrompt 业务系统提示词
	 * @param userPrompt 业务用户提示词
	 * @param businessSchema 业务 JSON Schema
	 * @return 聊天请求
	 */
	public ChatRequest build(String format, String systemPrompt, String userPrompt, JsonSchema businessSchema) {
		Objects.requireNonNull(businessSchema, "businessSchema");
		ChatRequest.Builder builder = ChatRequest.builder();
		if (Objects.equals(format, ModelProviderFormatEnums.OPENAI.getFormat())) {
			return builder.messages(messages(systemPrompt, userPrompt))
				.responseFormat(ResponseFormat.builder()
					.type(JSON)
					.jsonSchema(toStrictProviderSchema(businessSchema))
					.build())
				.build();
		}

		String schemaPrompt = promptBuilder.doRender(PromptCodeConstants.STRUCTURED_OUTPUT_USER,
				Map.of("userInput", userPrompt, "jsonSchema", toStandardSchema(businessSchema)));
		return builder.messages(messages(systemPrompt, schemaPrompt)).build();
	}

	private List<ChatMessage> messages(String systemPrompt, String userPrompt) {
		List<ChatMessage> messages = new ArrayList<>(2);
		if (StrUtil.isNotBlank(systemPrompt)) {
			messages.add(systemMessage(systemPrompt));
		}
		messages.add(userMessage(userPrompt));
		return messages;
	}

	/**
	 * 将业务可选字段转换为原生 strict 模式支持的“键必有、值可为 null”。
	 */
	JsonSchema toStrictProviderSchema(JsonSchema businessSchema) {
		return JsonSchema.builder()
			.name(businessSchema.name())
			.rootElement(adaptStrictElement(businessSchema.rootElement()))
			.build();
	}

	/**
	 * 将 Schema 对象序列化为标准 JSON Schema，供非原生模型通过提示词接收。
	 */
	String toStandardSchema(JsonSchema businessSchema) {
		try {
			return objectMapper.writeValueAsString(JsonSchemaElementJsonUtils.toMap(businessSchema.rootElement()));
		}
		catch (JsonProcessingException exception) {
			throw new CheckedException("结构化输出 JSON Schema 无法序列化", exception);
		}
	}

	private JsonSchemaElement adaptStrictElement(JsonSchemaElement schema) {
		if (schema instanceof JsonObjectSchema objectSchema) {
			Set<String> businessRequired = requiredFields(objectSchema.required());
			Map<String, JsonSchemaElement> properties = new LinkedHashMap<>();
			objectSchema.properties().forEach((name, property) -> {
				JsonSchemaElement strictProperty = adaptStrictElement(property);
				properties.put(name,
						businessRequired.contains(name) || allowsNull(strictProperty) ? strictProperty
								: nullable(strictProperty));
			});

			Map<String, JsonSchemaElement> definitions = objectSchema.definitions() == null ? null
					: new LinkedHashMap<>();
			if (definitions != null) {
				objectSchema.definitions()
					.forEach((name, definition) -> definitions.put(name, adaptStrictElement(definition)));
			}
			return JsonObjectSchema.builder()
				.description(objectSchema.description())
				.addProperties(properties)
				.required(new ArrayList<>(properties.keySet()))
				.additionalProperties(false)
				.definitions(definitions)
				.build();
		}
		if (schema instanceof JsonArraySchema arraySchema) {
			return JsonArraySchema.builder()
				.description(arraySchema.description())
				.items(adaptStrictElement(arraySchema.items()))
				.build();
		}
		if (schema instanceof JsonAnyOfSchema anyOfSchema) {
			return JsonAnyOfSchema.builder()
				.description(anyOfSchema.description())
				.anyOf(anyOfSchema.anyOf().stream().map(this::adaptStrictElement).toList())
				.build();
		}
		return schema;
	}

	private Set<String> requiredFields(List<String> requiredFields) {
		return requiredFields == null ? Set.of() : new LinkedHashSet<>(requiredFields);
	}

	private JsonSchemaElement nullable(JsonSchemaElement schema) {
		return JsonAnyOfSchema.builder().anyOf(schema, new JsonNullSchema()).build();
	}

	private boolean allowsNull(JsonSchemaElement schema) {
		if (schema instanceof JsonNullSchema) {
			return true;
		}
		if (schema instanceof JsonAnyOfSchema anyOfSchema) {
			return anyOfSchema.anyOf().stream().anyMatch(this::allowsNull);
		}
		return false;
	}

}
