package com.shiwensoft.frame.aigc.support.proxy;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiModelProviderEntity;
import com.shiwensoft.frame.aigc.mapper.AiModelMapper;
import com.shiwensoft.frame.aigc.mapper.AiModelProviderMapper;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.Resolution;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.ResolutionStatus;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link OpenAIProxyModelResolver} 代理模型解析测试。
 *
 * @author frame
 * @date 2026/08/17
 */
@ExtendWith(MockitoExtension.class)
class OpenAIProxyModelResolverTests {

	@Mock
	private AiModelMapper aiModelMapper;

	@Mock
	private AiModelProviderMapper aiModelProviderMapper;

	private OpenAIProxyModelResolver resolver;

	@BeforeEach
	void setUp() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AiModelEntity.class);
		resolver = new OpenAIProxyModelResolver(aiModelMapper, aiModelProviderMapper);
	}

	@Test
	void preservesQueryAndRemovesFragmentWhenAppendingPath() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(model("qwen-plus", ModelTypeEnums.CHAT, 1L)));
		AiModelProviderEntity provider = provider(ModelTypeEnums.CHAT);
		provider.setBaseUrl("https://example.com/v1?api-version=2024-02-01#internal");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolve("qwen-plus");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().upstreamUri().getPath()).isEqualTo("/v1/chat/completions");
		assertThat(resolution.target().upstreamUri().getRawQuery()).isEqualTo("api-version=2024-02-01");
		assertThat(resolution.target().upstreamUri().getFragment()).isNull();
	}

	@Test
	void doesNotAppendChatCompletionsTwice() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(model("qwen-plus", ModelTypeEnums.CHAT, 1L)));
		AiModelProviderEntity provider = provider(ModelTypeEnums.CHAT);
		provider.setBaseUrl("https://example.com/v1/chat/completions/?api-version=2024-02-01");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolve("qwen-plus");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().upstreamUri().toString())
				.isEqualTo("https://example.com/v1/chat/completions?api-version=2024-02-01");
	}

	@Test
	void returnsNotFoundWithoutLoadingProvider() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of());

		Resolution resolution = resolver.resolve("missing-model");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.NOT_FOUND);
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void rejectsAmbiguousModelsWithoutLoadingProvider() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(
				model("duplicate", ModelTypeEnums.CHAT, 1L),
				model("duplicate", ModelTypeEnums.REASON, 2L)));

		Resolution resolution = resolver.resolve("duplicate");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.AMBIGUOUS);
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void resolvesAccountAliasBeforeOriginalModelName() {
		AiModelEntity account = model("qwen-plus", ModelTypeEnums.CHAT, 2L);
		account.setName("account-two:qwen-plus");
		account.setProviderId(20L);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(
				model("account-two:qwen-plus", ModelTypeEnums.CHAT, 1L), account));
		when(aiModelProviderMapper.selectById(20L)).thenReturn(provider(ModelTypeEnums.CHAT));

		Resolution resolution = resolver.resolve("account-two:qwen-plus");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().modelId()).isEqualTo(2L);
		assertThat(resolution.target().modelName()).isEqualTo("qwen-plus");
		verify(aiModelProviderMapper).selectById(20L);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Wrapper<AiModelEntity>> captor = ArgumentCaptor.forClass(Wrapper.class);
		verify(aiModelMapper).selectList(captor.capture());
		assertThat(captor.getValue().getSqlSegment()).contains("name", "OR", "model_name", "model_type");
	}

	@Test
	void resolvesVisionCapableModelAsChat() {
		AiModelEntity chat = model("kimi-k3", ModelTypeEnums.CHAT, 1L);
		chat.setExtData("{\"vision\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(chat));
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider(ModelTypeEnums.CHAT));

		Resolution resolution = resolver.resolve("kimi-k3");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().modelId()).isEqualTo(1L);
		assertThat(resolution.target().modelType()).isEqualTo(ModelTypeEnums.CHAT.getType());
	}

	@Test
	void distinguishesDisabledModelFromMissingModel() {
		AiModelEntity disabled = model("qwen-disabled", ModelTypeEnums.CHAT, 1L);
		disabled.setEnabled(YesNoEnum.NO.getCode());
		when(aiModelMapper.selectList(any())).thenReturn(List.of(disabled));

		Resolution resolution = resolver.resolve("qwen-disabled");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.DISABLED);
		assertThat(resolution.modelId()).isEqualTo(1L);
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void rejectsUnsupportedProviderUrl() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(model("qwen-plus", ModelTypeEnums.CHAT, 1L)));
		AiModelProviderEntity provider = provider(ModelTypeEnums.CHAT);
		provider.setBaseUrl("file:///etc/passwd");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolve("qwen-plus");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.PROVIDER_INVALID);
	}

	@Test
	void rejectsProviderWithoutModelCapability() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(model("qwen-plus", ModelTypeEnums.CHAT, 1L)));
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider(ModelTypeEnums.EMBEDDING));

		Resolution resolution = resolver.resolve("qwen-plus");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.CAPABILITY_DISABLED);
	}

	@Test
	void resolvesConfiguredArkSeedreamImageWithoutResponseLimit() {
		AiModelEntity image = model("doubao-seedream-5-0-260128", ModelTypeEnums.IMAGE, 3L);
		image.setResponseLimit(null);
		image.setExtData("{\"image\":{\"profile\":\"seedream-5.0-pro\"}}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		AiModelProviderEntity provider = provider(ModelTypeEnums.IMAGE);
		provider.setProvider("Ark");
		provider.setBaseUrl("https://ark.cn-beijing.volces.com/api/v3");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolveImage("doubao-seedream-5-0-260128");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().upstreamUri().getPath()).isEqualTo("/api/v3/images/generations");
		assertThat(resolution.target().imageProfile()).isEqualTo(SeedreamImageProfile.SEEDREAM_5_PRO);
	}

	@Test
	void resolvesAliyunImageWithBailianNativeProtocol() {
		AiModelEntity image = model("qwen-image-3.0", ModelTypeEnums.IMAGE, 5L);
		image.setResponseLimit(null);
		image.setExtData(null);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		AiModelProviderEntity provider = provider(ModelTypeEnums.IMAGE);
		provider.setProvider("Aliyun");
		provider.setBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolveImage("qwen-image-3.0");

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().upstreamUri().getPath())
				.isEqualTo("/api/v1/services/aigc/multimodal-generation/generation");
		assertThat(resolution.target().imageProfile().protocol())
				.isEqualTo(ImageProxyProtocol.BAILIAN_QWEN_IMAGE);
		assertThat(resolution.target().imageProfile()).isEqualTo(BailianImageProfile.QWEN_IMAGE);
		assertThat(resolution.target().imageProfile().sizes()).isEmpty();
	}

	@Test
	void resolvesConfiguredDefaultImageWhenModelNameIsBlank() {
		AiModelEntity image = model("grok-imagine", ModelTypeEnums.IMAGE, 3L);
		image.setDefaultModel(YesNoEnum.YES.getCode());
		AiModelEntity oldDefault = model("gpt-image-2", ModelTypeEnums.IMAGE, 4L);
		oldDefault.setDefaultModel(YesNoEnum.YES.getCode());
		oldDefault.setExtData("{\"image\":{\"profile\":\"gpt-image-2\"}}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image, oldDefault));
		AiModelProviderEntity provider = provider(ModelTypeEnums.IMAGE);
		provider.setProvider("OpenAI");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolveImage(null);

		assertThat(resolution.isResolved()).isTrue();
		assertThat(resolution.target().modelName()).isEqualTo("grok-imagine");
		assertThat(resolution.target().imageProfile()).isEqualTo(OpenAiImageProfile.OPENAI_IMAGE_V1);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Wrapper<AiModelEntity>> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(aiModelMapper).selectList(queryCaptor.capture());
		AbstractWrapper<?, ?, ?> query = (AbstractWrapper<?, ?, ?>) queryCaptor.getValue();
		assertThat(query.getSqlSegment()).contains("model_type", "default_model").doesNotContain("model_name");
		assertThat(query.getParamNameValuePairs().values())
				.contains(ModelTypeEnums.IMAGE.getType(), YesNoEnum.YES.getCode());
	}

	@Test
	void rejectsImageWithoutExplicitSeedreamProfile() {
		AiModelEntity image = model("custom-endpoint", ModelTypeEnums.IMAGE, 3L);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		AiModelProviderEntity provider = provider(ModelTypeEnums.IMAGE);
		provider.setProvider("Ark");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution resolution = resolver.resolveImage("custom-endpoint");

		assertThat(resolution.status()).isEqualTo(ResolutionStatus.IMAGE_PROFILE_REQUIRED);
	}

	@Test
	void resolvesOpenAiGptImageGenerationEndpoint() {
		AiModelEntity image = model("gpt-image-2", ModelTypeEnums.IMAGE, 4L);
		image.setResponseLimit(null);
		image.setExtData("{\"image\":{\"profile\":\"gpt-image-2\"}}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		AiModelProviderEntity provider = provider(ModelTypeEnums.IMAGE);
		provider.setProvider("OpenAI");
		provider.setBaseUrl("https://api.openai.com/v1");
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

		Resolution generation = resolver.resolveImage("gpt-image-2");

		assertThat(generation.isResolved()).isTrue();
		assertThat(generation.target().upstreamUri().getPath()).isEqualTo("/v1/images/generations");
		assertThat(generation.target().imageProfile()).isEqualTo(OpenAiImageProfile.GPT_IMAGE_2);
	}

	private AiModelEntity model(String modelName, ModelTypeEnums modelType, Long id) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(10L);
		model.setModelName(modelName);
		model.setModelType(modelType.getType());
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setResponseLimit(100);
		return model;
	}

	private AiModelProviderEntity provider(ModelTypeEnums... capabilities) {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(10L);
		provider.setName("OpenAI Compatible");
		provider.setApiKey("upstream-secret");
		provider.setBaseUrl("https://example.com/v1");
		provider.setProviderCapabilities(java.util.Arrays.stream(capabilities)
				.map(ModelTypeEnums::getType)
				.toArray(String[]::new));
		return provider;
	}

}
