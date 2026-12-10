package com.shiwensoft.frame.aigc.support.structured;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.support.aippt.AipptStructuredOutputSchemas;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderStructuredOutputSchemas;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.internal.JsonSchemaElementJsonUtils;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructuredOutputRequestBuilderTests {

	private static final JsonSchema BUSINESS_SCHEMA = JsonSchema.builder()
		.name("ExampleResult")
		.rootElement(JsonObjectSchema.builder()
			.addStringProperty("requiredValue")
			.addStringProperty("optionalValue")
			.addProperty("nested",
					JsonObjectSchema.builder()
						.addProperty("id", JsonIntegerSchema.builder().build())
						.addProperty("note", JsonStringSchema.builder().build())
						.required("id")
						.additionalProperties(false)
						.build())
			.required("requiredValue")
			.additionalProperties(false)
			.build())
		.build();

	private final ObjectMapper objectMapper = new ObjectMapper();

	private final PromptBuilder promptBuilder = mock(PromptBuilder.class);

	private final StructuredOutputRequestBuilder builder = new StructuredOutputRequestBuilder(promptBuilder,
			objectMapper);

	@Test
	void nativeSchemaKeepsBusinessRequiredAndAdaptsOptionalValuesToNullable() throws Exception {
		ChatRequest request = builder.build(ModelProviderFormatEnums.OPENAI.getFormat(), "system", "user",
				BUSINESS_SCHEMA);

		assertThat(request.responseFormat()).isNotNull();
		assertThat(request.responseFormat().jsonSchema().name()).isEqualTo("ExampleResult");
		JsonNode strict = objectMapper
			.valueToTree(JsonSchemaElementJsonUtils.toMap(request.responseFormat().jsonSchema().rootElement()));
		assertThat(strict.path("required")).extracting(JsonNode::textValue)
			.containsExactly("requiredValue", "optionalValue", "nested");
		assertThat(strict.at("/properties/requiredValue/anyOf").isMissingNode()).isTrue();
		assertThat(strict.at("/properties/optionalValue/anyOf/1/type").textValue()).isEqualTo("null");
		assertThat(strict.at("/properties/nested/anyOf/0/required")).extracting(JsonNode::textValue)
			.containsExactly("id", "note");
		assertThat(strict.at("/properties/nested/anyOf/0/properties/note/anyOf/1/type").textValue())
			.isEqualTo("null");
		assertThat(strict.at("/properties/nested/anyOf/0/additionalProperties").booleanValue()).isFalse();
	}

	@Test
	void fallbackModelReceivesCanonicalBusinessSchemaThroughManagedPrompt() throws Exception {
		String standardSchema = builder.toStandardSchema(BUSINESS_SCHEMA);
		Map<String, Object> variables = Map.of("userInput", "user", "jsonSchema", standardSchema);
		when(promptBuilder.doRender(PromptCodeConstants.STRUCTURED_OUTPUT_USER, variables))
			.thenReturn("wrapped");

		ChatRequest request = builder.build(ModelProviderFormatEnums.OTHER.getFormat(), "system", "user",
				BUSINESS_SCHEMA);

		assertThat(request.responseFormat()).isNull();
		assertThat(((UserMessage) request.messages().get(1)).singleText()).isEqualTo("wrapped");
		JsonNode canonical = objectMapper.readTree(standardSchema);
		assertThat(canonical.path("type").textValue()).isEqualTo("object");
		assertThat(canonical.path("required")).extracting(JsonNode::textValue).containsExactly("requiredValue");
		assertThat(canonical.at("/properties/optionalValue/type").textValue()).isEqualTo("string");
		verify(promptBuilder).doRender(eq(PromptCodeConstants.STRUCTURED_OUTPUT_USER), eq(variables));
	}

	@Test
	void businessSchemasAreBuiltAsTypedSchemasAndPreserveRequiredFieldsAndDefinitions() throws Exception {
		JsonNode aipptOutline = objectMapper.readTree(builder.toStandardSchema(AipptStructuredOutputSchemas.OUTLINE));
		assertThat(aipptOutline.path("required")).extracting(JsonNode::textValue).containsExactly("sections");
		assertThat(aipptOutline.at("/properties/sections/items/required")).extracting(JsonNode::textValue)
			.containsExactly("title", "pages");
		assertThat(aipptOutline.at("/properties/sections/items/properties/description/type").textValue())
			.isEqualTo("string");

		JsonNode aiTenderOutline = objectMapper
			.readTree(builder.toStandardSchema(AiTenderStructuredOutputSchemas.OUTLINE));
		assertThat(aiTenderOutline.at("/properties/nodes/items/$ref").textValue()).isEqualTo("#/$defs/node");
		assertThat(aiTenderOutline.at("/$defs/node/properties/children/items/$ref").textValue())
			.isEqualTo("#/$defs/node");
		assertThat(aiTenderOutline.at("/$defs/node/required")).extracting(JsonNode::textValue)
			.containsExactly("title", "level");
	}

}
