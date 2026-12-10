package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.lang.Pair;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiModelCatalogDTO;
import com.shiwensoft.frame.aigc.dto.AiModelRuntimeCatalogDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiModelProviderEntity;
import com.shiwensoft.frame.aigc.mapper.AiModelMapper;
import com.shiwensoft.frame.aigc.mapper.AiModelProviderMapper;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.support.handler.model.OpenAIModelHandler;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import com.shiwensoft.frame.aigc.config.AiEmbedInitRunner;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import dev.langchain4j.model.chat.StreamingChatModel;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/**
 * {@link AiModelServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/06/18
 */
@ExtendWith(MockitoExtension.class)
class AiModelServiceImplTests {

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private AiKnowledgeProperties aiKnowledgeProperties;

	@Mock
	private AiModelProviderMapper aiModelProviderMapper;

	@Mock
	private AiModelMapper aiModelMapper;

	private AiModelServiceImpl service;

	@BeforeEach
	void setUp() throws Exception {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AiModelEntity.class);
		service = new AiModelServiceImpl(modelProvider, aiKnowledgeProperties, aiModelProviderMapper);
		Field baseMapperField = findField(service.getClass(), "baseMapper");
		baseMapperField.setAccessible(true);
		baseMapperField.set(service, aiModelMapper);
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({ "TypeSafe,jev-1.13.0", "Siliconflow,diffusiongemma",
			"Aliyun,decision-model-preview", "Siliconflow,Kev-4b", "Siliconflow,SemIf", "Ollama,tev1:0.8b" })
	void savesAndResolvesSupportedDecisionModels(String providerCode, String modelName) {
		AiModelProviderEntity provider = runtimeProvider(10L, "https://models.example/v1", "Decision");
		provider.setProvider(providerCode);
		if ("Ollama".equals(providerCode))
			provider.setApiKey(null);
		when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);
		AiModelCatalogDTO catalog = modelCatalog("Decision", modelName);
		service.saveProviderModel(10L, catalog);
		org.mockito.ArgumentCaptor<AiModelEntity> saved = org.mockito.ArgumentCaptor.forClass(AiModelEntity.class);
		verify(aiModelMapper).insert(saved.capture());
		AiModelEntity model = saved.getValue();
		assertThat(model.getProvider()).isEqualTo(providerCode);
		assertThat(model.getModelType()).isEqualTo("Decision");
		assertThat(model.getModelName()).isEqualTo(modelName);
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(model);
		assertThat(service.resolveDefaultDecisionModel()).isSameAs(model);
		assertThat(model.getApiKey()).isEqualTo(provider.getApiKey());
		assertThat(model.getBaseUrl()).isEqualTo(provider.getBaseUrl());
		var check = new com.shiwensoft.frame.aigc.dto.AiModelProviderCheckDTO();
		check.setModelType("Decision");
		check.setModelName(modelName);
		assertThat(service.checkProvider(10L, check).getData()).isEqualTo(Boolean.TRUE);
		verify(modelProvider, never()).support(any());
	}

	@Test
	void removesCustomProviderAndClearsCache() {
		AiModelProviderEntity provider = provider();
		provider.setProvider("AAAA");
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L);

		assertThat(provider.isDeletable()).isTrue();
		service.removeProvider(3L);

		verify(aiModelProviderMapper).deleteById(3L);
		verify(modelProvider).clearModels();
	}

	@Test
	void rejectsProtectedProviderDeletion() {
		AiModelProviderEntity provider = provider();
		provider.setProvider("DeepSeek");
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider);
		assertThat(provider.isDeletable()).isFalse();
		assertThatThrownBy(() -> service.removeProvider(3L)).isInstanceOf(CheckedException.class)
			.hasMessage("内置厂商不可删除");

		provider.setProvider("AAAA");
		when(aiModelMapper.selectCount(any())).thenReturn(1L);
		assertThatThrownBy(() -> service.removeProvider(3L)).isInstanceOf(CheckedException.class)
			.hasMessage("该厂商下仍有模型配置，请先删除模型");

		verify(aiModelProviderMapper, never()).deleteById(3L);
		verify(modelProvider, never()).clearModels();
	}

	@Test
	void chatDefaultIsSharedAndThinkingOverridesOnlyItsOwnRuntimeAndCache() {
		AiModelEntity configured = chatModel(1L, 3L, "deepseek-flash", true);
		configured.setProvider("DeepSeek");
		configured.setName("DeepSeek:deepseek-flash");
		String configuredExt = "{\"thinking\":{\"type\":\"disabled\"},\"vision\":true,\"json\":true}";
		configured.setExtData(configuredExt);
		AiModelProviderEntity provider = provider();
		provider.setProvider("DeepSeek");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(configured));
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider);

		AiModelEntity thinkingDefault = service.resolveRuntimeModel(null, ModelTypeEnums.CHAT, true);
		AiModelEntity ordinaryDefault = service.resolveRuntimeModel(null, ModelTypeEnums.CHAT, false);
		assertThat(thinkingDefault.getId()).isEqualTo(ordinaryDefault.getId());
		assertThat(thinkingDefault).isNotSameAs(configured);
		assertThat(JSONUtil.parseObj(thinkingDefault.getExtData()).getJSONObject("thinking").getStr("type"))
			.isEqualTo("enabled");
		assertThat(JSONUtil.parseObj(thinkingDefault.getExtData()).getBool("vision")).isTrue();
		assertThat(JSONUtil.parseObj(thinkingDefault.getExtData()).getBool("json")).isTrue();
		assertThat(ordinaryDefault.getExtData()).isEqualTo(configuredExt);
		assertThat(configured.getExtData()).isEqualTo(configuredExt);

		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(configured);
		OpenAIModelHandler handler = mock(OpenAIModelHandler.class, CALLS_REAL_METHODS);
		doAnswer(invocation -> service.resolveRuntimeModel(invocation.getArgument(0), invocation.getArgument(1),
				invocation.getArgument(2)))
			.when(handler)
			.resolveRuntimeModel(any(), any(), any());
		doAnswer(invocation -> Pair.of(mock(StreamingChatModel.class), mock(AiStreamAssistantService.class)))
			.when(handler)
			.buildAiStreamAssistant(any());
		handler.clearModels();
		try {
			var ordinary = handler.getAiStreamAssistant(configured.getName());
			var thinking = handler.getAiStreamAssistant(configured.getName(), true);
			assertThat(thinking).isNotSameAs(ordinary);
			assertThat(handler.getAiStreamAssistant(configured.getName())).isSameAs(ordinary);
			assertThat(handler.getAiStreamAssistant(configured.getName(), true)).isSameAs(thinking);
			ArgumentCaptor<AiModelEntity> runtimeCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
			verify(handler, times(2)).buildAiStreamAssistant(runtimeCaptor.capture());
			assertThat(runtimeCaptor.getAllValues().get(0).getExtData()).isEqualTo(configuredExt);
			assertThat(JSONUtil.parseObj(runtimeCaptor.getAllValues().get(1).getExtData())
				.getJSONObject("thinking")
				.getStr("type")).isEqualTo("enabled");
		}
		finally {
			handler.clearModels();
		}

		configured.setExtData(thinkingDefault.getExtData());
		when(aiModelMapper.selectCount(any())).thenReturn(0L);
		service.updateModel(configured);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Wrapper<AiModelEntity>> resetCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(aiModelMapper).update(any(AiModelEntity.class), resetCaptor.capture());
		assertThat(resetCaptor.getValue().getSqlSegment()).contains("model_type", "default_model")
			.doesNotContain("ext_data", "id IN");
		assertThat(service.resolveRuntimeModel(null, ModelTypeEnums.CHAT).getExtData())
			.isEqualTo(thinkingDefault.getExtData());
	}

	@Test
	void thinkingRejectsUnknownProviderWithoutFallingBackOrChangingConfiguration() {
		AiModelEntity configured = chatModel(1L, 3L, "custom-chat", true);
		configured.setProvider("CustomProvider");
		configured.setExtData("{\"json\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(configured));

		assertThatThrownBy(() -> service.resolveRuntimeModel(null, ModelTypeEnums.CHAT, true))
			.isInstanceOf(CheckedException.class)
			.hasMessageContaining("思考参数");
		assertThat(configured.getExtData()).isEqualTo("{\"json\":true}");
		verify(aiKnowledgeProperties, never()).getDefaultModel();
	}

	@Test
	void resolveRuntimeVoiceModelSelectsDefaultByVoiceType() {
		AiModelEntity ttsModel = voiceModel(1L, "Aliyun:qwen3-tts-flash-realtime", "qwen3-tts-flash-realtime", 0);
		AiModelEntity asrModel = voiceModel(2L, "Aliyun:qwen3-asr-flash-realtime", "qwen3-asr-flash-realtime", 1);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(asrModel, ttsModel));
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider());

		AiModelEntity result = service.resolveRuntimeVoiceModel(null, VoiceTypeEnums.TEXT_TO_SPEECH);

		assertThat(result.getName()).isEqualTo("Aliyun:qwen3-tts-flash-realtime");
		assertThat(result.getApiKey()).isEqualTo("api-key");
		assertThat(result.getBaseUrl()).isEqualTo("https://dashscope.aliyuncs.com");
	}

	@Test
	void resolveRuntimeVoiceModelRejectsMismatchedVoiceType() {
		AiModelEntity asrModel = voiceModel(2L, "Aliyun:qwen3-asr-flash-realtime", "qwen3-asr-flash-realtime", 1);
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(asrModel);

		AiModelEntity result = service.resolveRuntimeVoiceModel(asrModel.getName(), VoiceTypeEnums.TEXT_TO_SPEECH);

		assertThat(result).isNull();
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void resolveRuntimeModelSelectsDefaultNonMultimodalEmbeddingModel() {
		AiModelEntity multimodalModel = embeddingModel(1L, "Aliyun:multimodal-embedding-v1", "multimodal-embedding-v1",
				true);
		AiModelEntity textModel = embeddingModel(2L, "Aliyun:text-embedding-v4", "text-embedding-v4", false);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(multimodalModel, textModel));
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider());

		AiModelEntity result = service.resolveRuntimeModel(null, ModelTypeEnums.EMBEDDING);

		assertThat(result.getName()).isEqualTo("Aliyun:text-embedding-v4");
		assertThat(result.getApiKey()).isEqualTo("api-key");
		assertThat(result.getBaseUrl()).isEqualTo("https://dashscope.aliyuncs.com");
	}

	@Test
	void getDefaultMultimodalEmbeddingModelSelectsMultimodalGroup() {
		AiModelEntity textModel = embeddingModel(1L, "Aliyun:text-embedding-v4", "text-embedding-v4", false);
		AiModelEntity multimodalModel = embeddingModel(2L, "Aliyun:multimodal-embedding-v1", "multimodal-embedding-v1",
				true);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(textModel, multimodalModel));
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider());

		AiModelEntity result = service.getDefaultMultimodalEmbeddingModel();

		assertThat(result.getName()).isEqualTo("Aliyun:multimodal-embedding-v1");
		assertThat(result.getApiKey()).isEqualTo("api-key");
		assertThat(result.getBaseUrl()).isEqualTo("https://dashscope.aliyuncs.com");
	}

	@Test
	void updateModelResetsOnlySameEmbeddingMultimodalGroup() {
		AiModelEntity textModel = embeddingModel(1L, "Aliyun:text-embedding-v4", "text-embedding-v4", false);
		AiModelEntity multimodalModel = embeddingModel(2L, "Aliyun:multimodal-embedding-v1", "multimodal-embedding-v1",
				true);
		AiModelEntity nextDefault = embeddingModel(3L, "Aliyun:multimodal-embedding-next", "multimodal-embedding-next",
				true);
		when(aiModelProviderMapper.selectById(3L)).thenReturn(provider());
		when(aiModelMapper.selectCount(any())).thenReturn(0L);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(textModel, multimodalModel));

		try (var events = org.mockito.Mockito.mockStatic(SpringContextHolder.class,
				org.mockito.Mockito.withSettings().mockMaker(org.mockito.MockMakers.INLINE))) {
			TransactionSynchronizationManager.initSynchronization();
			try {
				service.updateModel(nextDefault);
				events.verifyNoInteractions();
				TransactionSynchronizationManager.getSynchronizations().forEach(callback -> callback.afterCommit());
				events.verify(() -> SpringContextHolder.publishEvent(any(AiEmbedInitRunner.EmbedInitEvent.class)));
			}
			finally {
				TransactionSynchronizationManager.clearSynchronization();
			}
		}

		ArgumentCaptor<AiModelEntity> resetModelCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Wrapper<AiModelEntity>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(aiModelMapper).update(resetModelCaptor.capture(), wrapperCaptor.capture());
		assertThat(resetModelCaptor.getValue().getDefaultModel()).isEqualTo(YesNoEnum.NO.getCode());
		AbstractWrapper<?, ?, ?> updateWrapper = (AbstractWrapper<?, ?, ?>) wrapperCaptor.getValue();
		assertThat(updateWrapper.getSqlSegment()).contains("id IN");
		assertThat(updateWrapper.getParamNameValuePairs().values()).containsExactly(2L);
	}

	@Test
	void saveProviderModelAllowsLocalProviderWithoutApiKey() {
		AiModelProviderEntity provider = localProvider();
		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.CHAT.getType(), "qwen3");
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L);

		assertThatCode(() -> service.saveProviderModel(provider.getId(), catalog)).doesNotThrowAnyException();

		ArgumentCaptor<AiModelEntity> modelCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
		verify(aiModelMapper).insert(modelCaptor.capture());
		assertThat(modelCaptor.getValue().getProvider()).isEqualTo("Ollama");
		assertThat(modelCaptor.getValue().getName()).isEqualTo("Ollama:qwen3");
	}

	@Test
	void saveProviderModelDefaultsResponseLimitWhenEnabledFromCatalog() {
		AiModelProviderEntity provider = localProvider();
		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.CHAT.getType(), "qwen3");
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L);

		service.saveProviderModel(provider.getId(), catalog);

		ArgumentCaptor<AiModelEntity> modelCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
		verify(aiModelMapper).insert(modelCaptor.capture());
		assertThat(modelCaptor.getValue().getResponseLimit()).isEqualTo(102400);
	}

	@Test
	void updateProviderModelKeepsOldArkVoiceApiKeyWhenSubmittedValueIsMasked() {
		AiModelEntity oldModel = arkVoiceModel(7L, "Ark:seed-tts-2.0", "seed-tts-2.0", 0, "voice-secret-123456");
		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.VOICE.getType(), "seed-tts-2.0");
		catalog.setExtData("{\"voiceType\":0,\"apiKey\":\"***456\"}");
		when(aiModelMapper.selectById(7L)).thenReturn(oldModel);
		when(aiModelProviderMapper.selectById(5L)).thenReturn(arkProvider());
		when(aiModelMapper.selectCount(any())).thenReturn(0L);

		R<AiModelEntity> result = service.updateProviderModel(7L, catalog);

		ArgumentCaptor<AiModelEntity> modelCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
		verify(aiModelMapper).updateById(modelCaptor.capture());
		assertThat(JSONUtil.parseObj(modelCaptor.getValue().getExtData()).getStr("apiKey"))
			.isEqualTo("voice-secret-123456");
		assertThat(result.getData().getExtData()).doesNotContain("voice-secret");
		assertThat(JSONUtil.parseObj(result.getData().getExtData()).getStr("apiKey")).isEqualTo("***456");
	}

	@Test
	void listProviderModelsMasksArkVoiceApiKey() {
		AiModelEntity model = arkVoiceModel(7L, "Ark:seed-tts-2.0", "seed-tts-2.0", 0, "voice-secret-123456");
		when(aiModelProviderMapper.selectById(5L)).thenReturn(arkProvider());
		when(aiModelMapper.selectList(any())).thenReturn(List.of(model));

		R<List<AiModelEntity>> result = service.listProviderModels(5L);

		String extData = result.getData().get(0).getExtData();
		assertThat(extData).doesNotContain("voice-secret");
		assertThat(JSONUtil.parseObj(extData).getStr("apiKey")).isEqualTo("***456");
	}

	@Test
	void getRuntimeCatalogReturnsEmptyCatalogWhenNoModels() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of());

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.providers()).isEmpty();
		assertThat(catalog.defaultModel()).isNull();
		assertThat(catalog.realtimeSpeechRecognition()).isNull();
		verify(aiModelProviderMapper, never()).selectBatchIds(any());
	}

	@Test
	void getRuntimeCatalogPublishesSupportedRealtimeSpeechRecognitionCapability() {
		AiModelEntity chat = chatModel(1L, 10L, "qwen-plus", true);
		AiModelEntity tts = voiceModel(2L, "Aliyun:qwen3-tts-flash-realtime", "qwen3-tts-flash-realtime", 0);
		tts.setExtData("{\"voiceType\":0,\"stream\":true}");
		AiModelEntity asr = voiceModel(3L, "Aliyun:qwen3-asr-flash-realtime", "qwen3-asr-flash-realtime", 1);
		asr.setExtData("{\"voiceType\":1,\"stream\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(chat), List.of(tts, asr));
		when(aiModelProviderMapper.selectBatchIds(any()))
			.thenReturn(List.of(runtimeProvider(10L, "https://dashscope.aliyuncs.com", ModelTypeEnums.CHAT.getType())));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.realtimeSpeechRecognition())
			.isEqualTo(new AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition("Aliyun:qwen3-asr-flash-realtime",
					"qwen3-asr-flash-realtime", "Aliyun", 16000, "pcm_s16le"));
		assertThat(catalog.providers()).flatExtracting(AiModelRuntimeCatalogDTO.Provider::models)
			.extracting(AiModelRuntimeCatalogDTO.Model::type)
			.doesNotContain(ModelTypeEnums.VOICE.getType());
	}

	@Test
	void getRuntimeCatalogPublishesDeepSeekFileRecognitionWithoutAdvertisingItAsRealtime() {
		AiModelEntity asr = voiceModel(6L, "DeepSeek:deepseek-asr", "deepseek-asr", 1);
		asr.setProvider("DeepSeek");
		asr.setDefaultModel(YesNoEnum.YES.getCode());
		asr.setExtData("{\"voiceType\":1,\"stream\":false}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(), List.of(asr));
		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();
		assertThat(catalog.realtimeSpeechRecognition()).isNull();
		assertThat(catalog.speechRecognition()).isEqualTo(new AiModelRuntimeCatalogDTO.SpeechRecognition(
				"DeepSeek:deepseek-asr", "deepseek-asr", "DeepSeek", 16000, "pcm_s16le", "file"));
	}

	@Test
	void getRuntimeCatalogPublishesArkRealtimeSpeechRecognitionCapability() {
		AiModelEntity asr = arkVoiceModel(5L, "Ark:bigmodel_async", "bigmodel_async", 1, "ark-key");
		asr.setExtData("{\"voiceType\":1,\"stream\":true,\"apiKey\":\"ark-key\"}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(), List.of(asr));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.realtimeSpeechRecognition())
			.isEqualTo(new AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition("Ark:bigmodel_async", "bigmodel_async",
					"Ark", 16000, "pcm_s16le"));
	}

	@Test
	void getRuntimeCatalogHidesUnsupportedOrDisabledRealtimeSpeechRecognitionModels() {
		AiModelEntity nonStreaming = voiceModel(2L, "Aliyun:qwen3-asr-flash", "qwen3-asr-flash", 1);
		nonStreaming.setExtData("{\"voiceType\":1,\"stream\":false}");
		AiModelEntity unsupported = voiceModel(3L, "Other:realtime-asr", "realtime-asr", 1);
		unsupported.setProvider("Other");
		unsupported.setExtData("{\"voiceType\":1,\"stream\":true}");
		AiModelEntity disabled = voiceModel(4L, "Aliyun:qwen3-asr-flash-realtime", "qwen3-asr-flash-realtime", 1);
		disabled.setEnabled(YesNoEnum.NO.getCode());
		disabled.setExtData("{\"voiceType\":1,\"stream\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(), List.of(nonStreaming, unsupported, disabled));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.realtimeSpeechRecognition()).isNull();
	}

	@Test
	void getRuntimeCatalogPublishesVisionCapabilityOnChatModelsWithoutCredentials() {
		AiModelEntity defaultChat = chatModel(1L, 10L, "qwen-plus", true);
		AiModelEntity vision = chatModel(2L, 10L, "qwen-vl-plus", false);
		vision.setExtData("{\"vision\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(defaultChat, vision));
		when(aiModelProviderMapper.selectBatchIds(any()))
			.thenReturn(List.of(runtimeProvider(10L, "https://dashscope.aliyuncs.com", ModelTypeEnums.CHAT.getType())));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.defaultModel()).isEqualTo("frame-10/qwen-plus");
		assertThat(catalog.providers()).hasSize(1);
		assertThat(catalog.providers().get(0).id()).isEqualTo("frame-10");
		assertThat(catalog.providers().get(0).models()).extracting(AiModelRuntimeCatalogDTO.Model::id)
			.containsExactly("qwen-plus", "qwen-vl-plus");
		assertThat(catalog.providers().get(0).models()).extracting(AiModelRuntimeCatalogDTO.Model::type)
			.containsExactly(ModelTypeEnums.CHAT.getType(), ModelTypeEnums.CHAT.getType());
		assertThat(catalog.providers().get(0).models()).extracting(AiModelRuntimeCatalogDTO.Model::vision)
			.containsExactly(false, true);
		assertThat(JSONUtil.toJsonStr(catalog)).doesNotContain("api-key", "dashscope.aliyuncs.com");

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Wrapper<AiModelEntity>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(aiModelMapper, times(2)).selectList(wrapperCaptor.capture());
		AbstractWrapper<?, ?, ?> query = (AbstractWrapper<?, ?, ?>) wrapperCaptor.getAllValues().get(0);
		assertThat(query.getSqlSegment()).contains("model_type IN");
		assertThat(query.getParamNameValuePairs().values()).contains(ModelTypeEnums.CHAT.getType(),
				ModelTypeEnums.REASON.getType(), ModelTypeEnums.IMAGE.getType());
	}

	@Test
	void getRuntimeCatalogPublishesOnlyProfiledArkImageModelsWithAnIndependentDefault() {
		AiModelEntity image = imageModel(3L, 20L, "doubao-seedream-5-0-260128", true, "seedream-5.0-pro");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		when(aiModelProviderMapper.selectBatchIds(any())).thenReturn(List.of(runtimeArkProvider(20L)));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.defaultModel()).isNull();
		assertThat(catalog.defaultImageModel()).isEqualTo("frame-20/doubao-seedream-5-0-260128");
		assertThat(catalog.providers()).hasSize(1);
		AiModelRuntimeCatalogDTO.Model published = catalog.providers().get(0).models().get(0);
		assertThat(published.type()).isEqualTo(ModelTypeEnums.IMAGE.getType());
		assertThat(published.imageProfile()).isNotNull();
		assertThat(published.imageProfile().id()).isEqualTo("seedream-5.0-pro");
		assertThat(published.imageProfile().protocol()).isEqualTo("ark-seedream-v1");
		assertThat(published.imageProfile().sizes()).isEmpty();
		assertThat(JSONUtil.toJsonStr(catalog)).doesNotContain("ark-secret", "ark.cn-beijing.volces.com");
	}

	@Test
	void getRuntimeCatalogPublishesProfiledOpenAiGptImageModel() {
		AiModelEntity image = imageModel(4L, 30L, "gpt-image-2", true, "gpt-image-2");
		image.setProvider("OpenAI");
		image.setName("GPT Image 2");
		AiModelProviderEntity provider = runtimeProvider(30L, "https://api.openai.com/v1",
				ModelTypeEnums.IMAGE.getType());
		provider.setProvider("OpenAI");
		provider.setName("OpenAI");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		when(aiModelProviderMapper.selectBatchIds(any())).thenReturn(List.of(provider));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.defaultImageModel()).isEqualTo("frame-30/gpt-image-2");
		AiModelRuntimeCatalogDTO.ImageProfile profile = catalog.providers().get(0).models().get(0).imageProfile();
		assertThat(profile.id()).isEqualTo("gpt-image-2");
		assertThat(profile.protocol()).isEqualTo("openai-image-v1");
		assertThat(profile.maxReferenceImages()).isEqualTo(16);
		assertThat(profile.sizes()).isEmpty();
		assertThat(JSONUtil.toJsonStr(catalog)).doesNotContain("api-key", "api.openai.com");
	}

	@Test
	void getRuntimeCatalogPublishesDefaultOpenAiImageModelWithoutModelSpecificProfile() {
		AiModelEntity image = imageModel(5L, 30L, "grok-imagine", true, "gpt-image-2");
		image.setProvider("OpenAI");
		image.setName("Grok Imagine");
		image.setExtData(null);
		AiModelProviderEntity provider = runtimeProvider(30L, "http://localhost:8080/v1",
				ModelTypeEnums.IMAGE.getType());
		provider.setProvider("OpenAI");
		provider.setName("OpenAI协议");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		when(aiModelProviderMapper.selectBatchIds(any())).thenReturn(List.of(provider));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.defaultImageModel()).isEqualTo("frame-30/grok-imagine");
		AiModelRuntimeCatalogDTO.Model published = catalog.providers().get(0).models().get(0);
		assertThat(published.id()).isEqualTo("grok-imagine");
		assertThat(published.imageProfile().id()).isEqualTo("openai-image-v1");
		assertThat(published.imageProfile().protocol()).isEqualTo("openai-image-v1");
	}

	@Test
	void getRuntimeCatalogPublishesDefaultAliyunImageModelByImageType() {
		AiModelEntity image = imageModel(6L, 40L, "qwen-image-3.0", true, "unused");
		image.setProvider("Aliyun");
		image.setName("通义千问图像 3.0");
		image.setExtData(null);
		AiModelProviderEntity provider = runtimeProvider(40L, "https://dashscope.aliyuncs.com/compatible-mode/v1",
				ModelTypeEnums.IMAGE.getType());
		when(aiModelMapper.selectList(any())).thenReturn(List.of(image));
		when(aiModelProviderMapper.selectBatchIds(any())).thenReturn(List.of(provider));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.defaultImageModel()).isEqualTo("frame-40/qwen-image-3.0");
		AiModelRuntimeCatalogDTO.ImageProfile profile = catalog.providers().get(0).models().get(0).imageProfile();
		assertThat(profile.id()).isEqualTo("bailian-qwen-image-v1");
		assertThat(profile.protocol()).isEqualTo("bailian-qwen-image-v1");
		assertThat(profile.sizes()).isEmpty();
		assertThat(profile.defaultSize()).isEmpty();
		assertThat(JSONUtil.toJsonStr(catalog)).doesNotContain("api-key", "dashscope.aliyuncs.com");
	}

	@Test
	void resolveRuntimeVisionModelUsesSelectedVisionCapableChatModel() {
		AiModelEntity vision = chatModel(2L, 10L, "kimi-k3", false);
		vision.setExtData("{\"vision\":true}");
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(vision);
		when(aiModelProviderMapper.selectById(10L))
			.thenReturn(runtimeProvider(10L, "https://api.moonshot.cn/v1", ModelTypeEnums.CHAT.getType()));

		AiModelEntity resolved = service.resolveRuntimeVisionModel("Aliyun:kimi-k3");

		assertThat(resolved.getId()).isEqualTo(2L);
		assertThat(resolved.getModelType()).isEqualTo(ModelTypeEnums.CHAT.getType());
		assertThat(resolved.getApiKey()).isEqualTo("api-key");
	}

	@Test
	void resolveRuntimeModelKeepsKimiK31ReasoningProtocolWithoutChangingSavedModel() {
		for (String modelName : List.of("kimi-k3", "kimi-k3.1-pro", "kimi-k3.1-pro-highspeed")) {
			AiModelEntity model = chatModel(2L, 10L, modelName, false);
			model.setProvider("Kimi");
			model.setExtData("{\"thinking\":{\"type\":\"disabled\"},\"vision\":true}");
			when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(model);
			AiModelProviderEntity provider = runtimeProvider(10L, "https://api.moonshot.cn/v1",
					ModelTypeEnums.CHAT.getType());
			provider.setProvider("Kimi");
			when(aiModelProviderMapper.selectById(10L)).thenReturn(provider);

			AiModelEntity resolved = service.resolveRuntimeModel(modelName, ModelTypeEnums.CHAT, true);

			assertThat(JSONUtil.parseObj(resolved.getExtData()).getStr("reasoning_effort")).isEqualTo("max");
			assertThat(JSONUtil.parseObj(resolved.getExtData()).containsKey("thinking")).isFalse();
			assertThat(JSONUtil.parseObj(resolved.getExtData()).getBool("vision")).isTrue();
			assertThat(resolved.getTemperature()).isEqualTo(1.0);
			assertThat(resolved.getTopP()).isEqualTo(0.95);
			assertThat(model.getExtData()).isEqualTo("{\"thinking\":{\"type\":\"disabled\"},\"vision\":true}");
		}
	}

	@Test
	void resolveRuntimeVisionModelRejectsChatModelWithoutVisionCapability() {
		AiModelEntity chat = chatModel(1L, 10L, "qwen-plus", false);
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(chat);

		assertThatThrownBy(() -> service.resolveRuntimeVisionModel("Aliyun:qwen-plus"))
			.isInstanceOf(CheckedException.class)
			.hasMessage("聊天模型未开启视觉能力");
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void resolveRuntimeVisionModelUsesVisionCapableChatWhenRefBlank() {
		AiModelEntity chat = chatModel(1L, 10L, "qwen-plus", true);
		AiModelEntity vision = chatModel(2L, 10L, "qwen-vl-plus", false);
		vision.setExtData("{\"vision\":true}");
		when(aiModelMapper.selectList(any())).thenReturn(List.of(chat, vision));
		when(aiModelProviderMapper.selectById(10L))
			.thenReturn(runtimeProvider(10L, "https://dashscope.aliyuncs.com", ModelTypeEnums.CHAT.getType()));

		AiModelEntity resolved = service.resolveRuntimeVisionModel(null);

		assertThat(resolved.getId()).isEqualTo(2L);
		assertThat(resolved.getApiKey()).isEqualTo("api-key");
	}

	@Test
	void resolveRuntimeVisionModelRejectsWhenNoVisionCapableChatConfigured() {
		when(aiModelMapper.selectList(any())).thenReturn(List.of(chatModel(1L, 10L, "qwen-plus", true)));

		assertThatThrownBy(() -> service.resolveRuntimeVisionModel(null)).isInstanceOf(CheckedException.class)
			.hasMessage("请先配置已开启视觉能力的聊天模型");
		verify(aiModelProviderMapper, never()).selectById(any());
	}

	@Test
	void getRuntimeCatalogKeepsDisabledAndIncompleteModelsVisible() {
		AiModelEntity disabled = chatModel(1L, 10L, "disabled-chat", false);
		disabled.setEnabled(YesNoEnum.NO.getCode());
		AiModelEntity missingProvider = chatModel(2L, null, "orphan", false);
		when(aiModelMapper.selectList(any())).thenReturn(List.of(disabled, missingProvider));
		when(aiModelProviderMapper.selectBatchIds(any()))
			.thenReturn(List.of(runtimeProvider(10L, "not-a-url", ModelTypeEnums.REASON.getType())));

		AiModelRuntimeCatalogDTO catalog = service.getRuntimeCatalog();

		assertThat(catalog.providers()).extracting(AiModelRuntimeCatalogDTO.Provider::id)
			.containsExactly("frame-10", "frame-missing-2");
		assertThat(catalog.providers().get(0).models().get(0).enabled()).isFalse();
		assertThat(catalog.providers().get(1).models()).extracting(AiModelRuntimeCatalogDTO.Model::id)
			.containsExactly("orphan");
		assertThat(catalog.defaultModel()).isNull();
	}

	@Test
	void saveProviderModelAllowsDuplicateChatModelNameWithUniqueAlias() {
		AiModelProviderEntity provider = runtimeProvider(10L, "https://models.example/v1",
				ModelTypeEnums.CHAT.getType());
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L, 1L);

		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.CHAT.getType(), " duplicated ");
		catalog.setName("account-two:duplicated");
		service.saveProviderModel(provider.getId(), catalog);

		ArgumentCaptor<AiModelEntity> modelCaptor = ArgumentCaptor.forClass(AiModelEntity.class);
		verify(aiModelMapper).insert(modelCaptor.capture());
		assertThat(modelCaptor.getValue().getModelName()).isEqualTo("duplicated");
		assertThat(modelCaptor.getValue().getName()).isEqualTo("account-two:duplicated");
		verify(aiModelMapper).selectCount(any());
	}

	@Test
	void saveProviderModelRejectsAliasUsedByAnotherTenantAndOverlongModelName() {
		AiModelProviderEntity provider = runtimeProvider(10L, "https://models.example/v1",
				ModelTypeEnums.CHAT.getType());
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenAnswer(invocation -> TenantContextHolder.getTenantSkip() ? 1L : 0L);

		assertThatThrownBy(() -> service.saveProviderModel(provider.getId(),
				modelCatalog(ModelTypeEnums.CHAT.getType(), "deepseek-chat")))
			.isInstanceOf(CheckedException.class)
			.hasMessage("模型别名已存在");
		assertThat(TenantContextHolder.getTenantSkip()).isFalse();
		assertThatThrownBy(() -> service.saveProviderModel(provider.getId(),
				modelCatalog(ModelTypeEnums.CHAT.getType(), "m".repeat(101))))
			.isInstanceOf(CheckedException.class)
			.hasMessage("模型名称最多100个字符");
	}

	@Test
	void saveProviderModelRejectsLegacyVisionType() {
		AiModelProviderEntity provider = runtimeProvider(10L, "https://models.example/v1",
				ModelTypeEnums.CHAT.getType());
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);

		assertThatThrownBy(() -> service.saveProviderModel(provider.getId(), modelCatalog("Vision", "qwen-vl-plus")))
			.isInstanceOf(CheckedException.class)
			.hasMessage("模型类型不支持");
	}

	@Test
	void saveProviderModelRejectsNonBooleanVisionCapability() {
		AiModelProviderEntity provider = runtimeProvider(10L, "https://models.example/v1",
				ModelTypeEnums.CHAT.getType());
		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.CHAT.getType(), "qwen-vl-plus");
		catalog.setExtData("{\"vision\":\"true\"}");
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L, 0L);

		assertThatThrownBy(() -> service.saveProviderModel(provider.getId(), catalog))
			.isInstanceOf(CheckedException.class)
			.hasMessage("视觉能力必须为布尔值");
	}

	@Test
	void saveProviderModelRejectsDuplicateImageModelName() {
		AiModelProviderEntity provider = runtimeArkProvider(20L);
		AiModelCatalogDTO catalog = modelCatalog(ModelTypeEnums.IMAGE.getType(), "doubao-seedream-5-0-260128");
		catalog.setExtData("{\"image\":{\"profile\":\"seedream-5.0-pro\"}}");
		when(aiModelProviderMapper.selectById(provider.getId())).thenReturn(provider);
		when(aiModelMapper.selectCount(any())).thenReturn(0L, 1L);

		assertThatThrownBy(() -> service.saveProviderModel(provider.getId(), catalog))
			.isInstanceOf(CheckedException.class)
			.hasMessage("图片生成模型名称已存在");
	}

	@Test
	void resolveMineruRuntimeConfigUsesCacheUntilModelCacheCleared() {
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(mineruModel());
		when(aiModelProviderMapper.selectById(9L)).thenReturn(mineruProvider());

		assertThat(service.resolveMineruRuntimeConfig().isCloud()).isTrue();
		assertThat(service.resolveMineruRuntimeConfig().apiKey()).isEqualTo("mineru-token");
		verify(aiModelMapper, times(1)).selectOne(any(), eq(false));
		verify(aiModelProviderMapper, times(1)).selectById(9L);

		service.syncModel();
		assertThat(service.resolveMineruRuntimeConfig().isCloud()).isTrue();
		verify(aiModelMapper, times(2)).selectOne(any(), eq(false));
		verify(aiModelProviderMapper, times(2)).selectById(9L);
	}

	@Test
	void referencePreservingParserEnabledUsesDoclingAndKnowhereCache() {
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(null);
		when(aiModelMapper.selectCount(any())).thenReturn(0L, 1L);

		assertThat(service.isReferencePreservingParserEnabled()).isTrue();
		assertThat(service.isReferencePreservingParserEnabled()).isTrue();

		verify(aiModelMapper, times(2)).selectCount(any());
	}

	@Test
	void referencePreservingParserEnabledIgnoresPpocr() {
		when(aiModelMapper.selectOne(any(), eq(false))).thenReturn(null);
		when(aiModelMapper.selectCount(any())).thenReturn(0L, 0L, 1L);

		assertThat(service.isReferencePreservingParserEnabled()).isFalse();

		verify(aiModelMapper, times(2)).selectCount(any());
	}

	private AiModelEntity voiceModel(Long id, String name, String modelName, int voiceType) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(3L);
		model.setProvider("Aliyun");
		model.setName(name);
		model.setModelName(modelName);
		model.setModelType(ModelTypeEnums.VOICE.getType());
		model.setDefaultModel(YesNoEnum.YES.getCode());
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setExtData("{\"voiceType\":" + voiceType + "}");
		return model;
	}

	private AiModelEntity arkVoiceModel(Long id, String name, String modelName, int voiceType, String apiKey) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(5L);
		model.setProvider("Ark");
		model.setName(name);
		model.setModelName(modelName);
		model.setModelType(ModelTypeEnums.VOICE.getType());
		model.setDefaultModel(YesNoEnum.NO.getCode());
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setExtData("{\"voiceType\":" + voiceType + ",\"apiKey\":\"" + apiKey + "\"}");
		return model;
	}

	private AiModelEntity embeddingModel(Long id, String name, String modelName, boolean multimodal) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(3L);
		model.setProvider("Aliyun");
		model.setName(name);
		model.setModelName(modelName);
		model.setModelType(ModelTypeEnums.EMBEDDING.getType());
		model.setDefaultModel(YesNoEnum.YES.getCode());
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setDimensions(multimodal ? 1024 : 2048);
		model.setExtData("{\"multimodal\":\"" + (multimodal ? "1" : "0") + "\"}");
		return model;
	}

	private AiModelEntity mineruModel() {
		AiModelEntity model = new AiModelEntity();
		model.setId(9L);
		model.setProviderId(9L);
		model.setProvider("Mineru");
		model.setName("Mineru:mineru");
		model.setModelName("mineru");
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setExtData("{\"mode\":\"cloud\"}");
		return model;
	}

	private AiModelCatalogDTO modelCatalog(String modelType, String modelName) {
		AiModelCatalogDTO catalog = new AiModelCatalogDTO();
		catalog.setModelType(modelType);
		catalog.setModelName(modelName);
		catalog.setEnabled(YesNoEnum.YES.getCode());
		catalog.setDefaultModel(YesNoEnum.NO.getCode());
		return catalog;
	}

	private AiModelEntity chatModel(Long id, Long providerId, String modelName, boolean defaultModel) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(providerId);
		model.setProvider("Aliyun");
		model.setName("Aliyun:" + modelName);
		model.setModelName(modelName);
		model.setModelType(ModelTypeEnums.CHAT.getType());
		model.setDefaultModel(defaultModel ? YesNoEnum.YES.getCode() : YesNoEnum.NO.getCode());
		model.setEnabled(YesNoEnum.YES.getCode());
		return model;
	}

	private AiModelEntity imageModel(Long id, Long providerId, String modelName, boolean defaultModel, String profile) {
		AiModelEntity model = new AiModelEntity();
		model.setId(id);
		model.setProviderId(providerId);
		model.setProvider("Ark");
		model.setName("Ark:" + modelName);
		model.setModelName(modelName);
		model.setModelType(ModelTypeEnums.IMAGE.getType());
		model.setDefaultModel(defaultModel ? YesNoEnum.YES.getCode() : YesNoEnum.NO.getCode());
		model.setEnabled(YesNoEnum.YES.getCode());
		model.setExtData("{\"image\":{\"profile\":\"" + profile + "\"}}");
		return model;
	}

	private AiModelProviderEntity runtimeProvider(Long id, String baseUrl, String... capabilities) {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(id);
		provider.setProvider("Aliyun");
		provider.setName("通义");
		provider.setApiKey("api-key");
		provider.setBaseUrl(baseUrl);
		provider.setProviderCapabilities(capabilities);
		return provider;
	}

	private AiModelProviderEntity runtimeArkProvider(Long id) {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(id);
		provider.setProvider("Ark");
		provider.setName("火山方舟");
		provider.setApiKey("ark-secret");
		provider.setBaseUrl("https://ark.cn-beijing.volces.com/api/v3");
		provider.setProviderCapabilities(new String[] { ModelTypeEnums.IMAGE.getType() });
		return provider;
	}

	private AiModelProviderEntity provider() {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(3L);
		provider.setProvider("Aliyun");
		provider.setApiKey("api-key");
		provider.setBaseUrl("https://dashscope.aliyuncs.com");
		return provider;
	}

	private AiModelProviderEntity arkProvider() {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(5L);
		provider.setProvider("Ark");
		provider.setApiKey(null);
		provider.setBaseUrl("https://ark.cn-beijing.volces.com/api/v3");
		return provider;
	}

	private AiModelProviderEntity localProvider() {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(4L);
		provider.setProvider("Ollama");
		provider.setApiKey(null);
		provider.setBaseUrl("http://localhost:11434/v1");
		return provider;
	}

	private AiModelProviderEntity mineruProvider() {
		AiModelProviderEntity provider = new AiModelProviderEntity();
		provider.setId(9L);
		provider.setProvider("Mineru");
		provider.setApiKey("mineru-token");
		provider.setBaseUrl("https://mineru.net/api/v4");
		return provider;
	}

	private Field findField(Class<?> type, String fieldName) throws NoSuchFieldException {
		Class<?> current = type;
		while (current != null) {
			try {
				return current.getDeclaredField(fieldName);
			}
			catch (NoSuchFieldException ex) {
				current = current.getSuperclass();
			}
		}
		throw new NoSuchFieldException(fieldName);
	}

}
