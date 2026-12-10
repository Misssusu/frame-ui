package com.shiwensoft.frame.common.typesafe;

import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.exception.InvalidDecisionResponseException;
import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.internal.Json;
import dev.langchain4j.model.decision.request.DecisionRequest;
import dev.langchain4j.model.decision.request.YesNoQuestion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import dev.langchain4j.model.decision.request.ChoiceQuestion;
import dev.langchain4j.model.decision.request.ScaleQuestion;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TypeSafeDecisionModelTests {

	@Test
	void sendsImagesAndParsesBoxWithStandardAnswersSynchronouslyAndAsynchronously() {
		HttpClient client = mock(HttpClient.class);
		SuccessfulHttpResponse response = response("""
				{"model":"jev-1.14.0","answers":{
				  "visible":{"type":"noul","noul":0.95},
				  "mug":{"type":"box","box":{"top":0.2,"bottom":0.8,"left":0.1,"right":1.0000000002},"confidence":0.9}
				},"usage":{"input_tokens":100,"output_tokens":20}}
				""");
		when(client.execute(any())).thenReturn(response);
		when(client.executeAsync(any())).thenReturn(CompletableFuture.completedFuture(response));
		TypeSafeDecisionModel model = model(client);
		DecisionRequest listRequest = DecisionRequest.builder()
			.inputContents(List.of(TextContent.from("Find the mug"), ImageContent.from("aW1hZ2U=", "image/png")))
			.question("visible", YesNoQuestion.from("Is a mug visible?"))
			.question("mug", TypeSafeBoxQuestion.of("the mug"))
			.build();
		var sync = model.decide(listRequest);
		assertThat(sync.yesNo("visible").probability()).isEqualTo(0.95);
		assertThat(sync.answer("mug", TypeSafeBoxAnswer.class))
			.isEqualTo(TypeSafeBoxAnswer.builder().top(0.2).bottom(0.8).left(0.1).right(1.0).confidence(0.9).build());
		assertThat(sync.tokenUsage().inputTokenCount()).isEqualTo(100);
		ArgumentCaptor<HttpRequest> sent = ArgumentCaptor.forClass(HttpRequest.class);
		verify(client).execute(sent.capture());
		Map<?, ?> body = Json.fromJson(sent.getValue().body(), Map.class);
		assertThat(body.get("state")).isEqualTo("Find the mug\n\n{{langchain4j-image-1}}");
		assertThat(body.get("assets")).isEqualTo(
				Map.of("{{langchain4j-image-1}}", Map.of("type", "image", "format", "png", "data_base64", "aW1hZ2U=")));
		assertThat(sent.getValue().headers().get("TypeSafe-Danger-Zone-Images")).containsExactly("true");
		assertThat(((Map<?, ?>) body.get("questions")).get("mug"))
			.isEqualTo(Map.of("type", "box", "instructions", "the mug"));

		var async = model
			.decideAsync(
					listRequest.toBuilder().inputFields(Map.of("photo", ImageContent.from("aW1hZ2U=", "image/jpeg"))).build())
			.join();
		assertThat(async).isEqualTo(sync);
		verify(client).executeAsync(sent.capture());
		body = Json.fromJson(sent.getValue().body(), Map.class);
		assertThat(body.get("state")).isEqualTo(Map.of("photo", "{{langchain4j-image-1}}"));
		assertThat(body.get("assets")).isEqualTo(Map.of("{{langchain4j-image-1}}",
				Map.of("type", "image", "format", "jpeg", "data_base64", "aW1hZ2U=")));
	}

	@Test
	void rejectsInvalidBoxCoordinates() {
		HttpClient client = mock(HttpClient.class);
		when(client.execute(any())).thenReturn(response("""
				{"answers":{"mug":{"type":"box","box":{"top":0.8,"bottom":0.2,"left":0.1,"right":0.9}}}}
				"""));
		DecisionRequest request = DecisionRequest.builder()
			.inputFields(Map.of("photo", ImageContent.from("aW1hZ2U=", "image/png")))
			.question("mug", TypeSafeBoxQuestion.of("the mug in photo"))
			.build();
		assertThatThrownBy(() -> model(client).decide(request)).isInstanceOf(InvalidDecisionResponseException.class)
			.hasMessageContaining("invalid box");
		verify(client).execute(any());
	}

	@ParameterizedTest
	@ValueSource(strings = { "standard", "mixed", "box", "empty" })
	void delegatesStandardAnswersAndPreservesQuestionOrder(String mode) {
		HttpClient client = mock(HttpClient.class);
		when(client.execute(any())).thenReturn(response("""
				{"model":"jev-1.14.0","answers":{
				  "visible":{"type":"noul","noul":0.95},
				  "mug":{"type":"box","box":{"top":0.2,"bottom":0.8,"left":0.1,"right":0.9}},
				  "color":{"type":"choice","choice":"red","probabilities":{"red":0.9,"blue":0.1},"confidence":0.9},
				  "size":{"type":"score","score":0.7,"probabilities":{"0":0.3,"1":0.7}}
				},"usage":{"input_tokens":100,"output_tokens":20}}
				"""));
		boolean standardOnly = "standard".equals(mode) || "empty".equals(mode);
		var builder = DecisionRequest.builder().input("A red mug");
		if ("empty".equals(mode)) {
			builder.inputContents(List.of(TextContent.from("")));
		}
		if (!"box".equals(mode)) {
			builder.question("visible", YesNoQuestion.from("Is a mug visible?"));
		}
		if (!standardOnly) {
			builder.inputFields(Map.of("photo", ImageContent.from("aW1hZ2U=", "image/png")))
				.question("mug", TypeSafeBoxQuestion.of("the mug in photo"));
		}
		if (!"box".equals(mode)) {
			builder.question("color", ChoiceQuestion.builder().text("Color?").option("red").option("blue").build())
				.question("size",
						ScaleQuestion.builder().text("Size?").level("small").level("large", "Large mug").build());
		}
		var request = builder.build();
		var result = model(client).decide(request);
		assertThat(result.answers().keySet()).containsExactlyElementsOf(request.questions().keySet());
		assertThat(result.modelName()).isEqualTo("jev-1.14.0");
		assertThat(result.tokenUsage().inputTokenCount()).isEqualTo(100);
		if (!"box".equals(mode)) {
			assertThat(result.yesNo("visible").probability()).isEqualTo(0.95);
			assertThat(result.choice("color").value()).isEqualTo("red");
			assertThat(result.choice("color").probabilities()).containsEntry("red", 0.9);
			assertThat(result.scale("size").mean()).isEqualTo(0.7);
		}
		if (!standardOnly) {
			assertThat(result.answer("mug", TypeSafeBoxAnswer.class).confidence()).isNull();
		}
		ArgumentCaptor<HttpRequest> sent = ArgumentCaptor.forClass(HttpRequest.class);
		verify(client).execute(sent.capture());
		Map<?, ?> body = Json.fromJson(sent.getValue().body(), Map.class);
		assertThat(((Map<?, ?>) body.get("questions")).keySet().stream().map(Object::toString).toList())
			.containsExactlyElementsOf(request.questions().keySet());
		if (standardOnly) {
			assertThat(body.get("state")).isEqualTo("empty".equals(mode) ? "" : "A red mug");
			assertThat(body.containsKey("assets")).isFalse();
			assertThat(sent.getValue().headers()).doesNotContainKey("TypeSafe-Danger-Zone-Images");
		}
	}

	@Test
	void rejectsNaNConfidenceFromPublicBuilder() {
		assertThatThrownBy(() -> TypeSafeBoxAnswer.builder()
			.top(0.1)
			.bottom(0.9)
			.left(0.1)
			.right(0.9)
			.confidence(Double.NaN)
			.build()).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("confidence must be finite");
	}

	private static TypeSafeDecisionModel model(HttpClient client) {
		HttpClientBuilder builder = mock(HttpClientBuilder.class, RETURNS_SELF);
		when(builder.build()).thenReturn(client);
		return TypeSafeDecisionModel.builder()
			.apiKey("test-key")
			.modelName("jev-1.14.0")
			.httpClientBuilder(builder)
			.maxRetries(0)
			.build();
	}

	private static SuccessfulHttpResponse response(String body) {
		return SuccessfulHttpResponse.builder().statusCode(200).headers(Map.of()).body(body).build();
	}

}
