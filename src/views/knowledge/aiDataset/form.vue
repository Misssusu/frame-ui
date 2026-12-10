<template>
	<el-drawer v-model="visible" :title="drawerTitle" size="50%">
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="auto" v-loading="loading">
			<!-- Tab buttons -->
			<div role="tablist" class="mb-5 tabs tabs-boxed abs-bordered">
				<a role="tab" class="flex-1 tab" :class="{ 'tab-active': activeTab === 'basic' }" @click="activeTab = 'basic'"
					><span class="inline-flex items-center justify-center w-5 h-5 mr-2 text-white rounded-full bg-primary">1</span>
					{{ t('knowledgeAiDataset.basicSettings') }}
				</a>
				<a role="tab" class="flex-1 tab" :class="{ 'tab-active': activeTab === 'advanced' }" @click="activeTab = 'advanced'"
					><span class="inline-flex items-center justify-center w-5 h-5 mr-2 text-white rounded-full bg-primary">2</span>
					{{ t('knowledgeAiDataset.advancedSettings') }}
				</a>
				<a role="tab" class="flex-1 tab" :class="{ 'tab-active': activeTab === 'security' }" @click="activeTab = 'security'"
					><span class="inline-flex items-center justify-center w-5 h-5 mr-2 text-white rounded-full bg-primary">3</span>
					{{ t('knowledgeAiDataset.securitySettings') }}
				</a>
				<a role="tab" class="flex-1 tab" :class="{ 'tab-active': activeTab === 'tags' }" @click="activeTab = 'tags'"
					><span class="inline-flex items-center justify-center w-5 h-5 mr-2 text-white rounded-full bg-primary">4</span>
					{{ t('knowledgeAiDataset.semanticSettings') }}
				</a>
			</div>

			<!-- Basic Configuration Tab -->
			<div v-show="activeTab === 'basic'" class="px-2">
				<el-row :gutter="30">
					<el-col :span="24" class="mb-6">
						<el-form-item :label="t('knowledgeAiDataset.avatar')" prop="avatarUrl">
							<upload-img v-model="form.avatarUrl"></upload-img>
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30">
					<el-col :span="24" class="mb-6">
						<el-form-item :label="t('knowledgeAiDataset.name')" prop="name">
							<el-input v-model="form.name" maxlength="20" :placeholder="t('knowledgeAiDataset.enterAName')" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30">
					<el-col :span="24" class="mb-6">
						<el-form-item :label="t('knowledgeAiDataset.knowledgeBaseDescription')" prop="description">
							<el-input
								v-model="form.description"
								type="textarea"
								:placeholder="t('knowledgeAiDataset.describeTheContentOfThisKnowledgeBase')"
								maxlength="255"
								show-word-limit
								:rows="3"
							/>
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30">
					<el-col :span="12" class="mb-6">
						<el-form-item prop="knowledgeMode">
							<template #label>
								{{ t('knowledgeAiDataset.knowledgeBaseMode') }}
								<tip :content="t('knowledgeAiDataset.generalModeQ2aEmbedsQuestionsAndAnswersForDocumentRetrievalSupportMode')" />
							</template>
							<el-radio-group v-model="form.knowledgeMode" :disabled="true">
								<el-radio value="0">
									<div class="flex flex-col">
										<span> {{ t('knowledgeAiDataset.generalMode') }} </span>
									</div>
								</el-radio>
								<el-radio value="1">
									<div class="flex flex-col">
										<span> {{ t('knowledgeAiDataset.supportMode') }} </span>
									</div>
								</el-radio>
							</el-radio-group>
						</el-form-item>
					</el-col>
					<el-col :span="12" class="mb-6">
						<el-form-item prop="sortOrder">
							<template #label> {{ t('knowledgeAiDataset.sortOrder') }} <tip :content="t('knowledgeAiDataset.higherValuesAppearFirst')" /> </template>
							<el-input-number v-model="form.sortOrder" :min="1" :max="9999" :step="1" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30">
					<el-col :span="24" class="mb-6">
						<el-form-item :label="t('knowledgeAiDataset.welcomeMessage')" prop="welcomeMsg">
							<el-input
								v-model="form.welcomeMsg"
								type="textarea"
								:placeholder="t('knowledgeAiDataset.describeTheKnowledgeBaseInDetailToHelpAiUnderstandItsContent')"
								maxlength="1024"
								show-word-limit
								:rows="10"
							/>
						</el-form-item>
					</el-col>
				</el-row>
			</div>

			<!-- Advanced Configuration Tab -->
			<div v-show="activeTab === 'advanced'" class="px-2">
				<el-divider content-position="left"> {{ t('knowledgeAiDataset.modelSettings') }} </el-divider>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.vectorStore')" prop="storeId">
							<el-select
								v-model="form.storeId"
								:placeholder="t('knowledgeAiDataset.defaultVectorStoreHint')"
								clearable
								filterable
								:disabled="isEditMode"
							>
								<el-option v-for="item in storeList" :key="item.storeId" :label="item.name" :value="item.storeId" />
							</el-select>
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.embeddingModel')" prop="embeddingModel">
							<el-select
								v-model="form.embeddingModel"
								:placeholder="t('knowledgeAiDataset.selectAnEmbeddingModel')"
								clearable
								filterable
								:disabled="isEditMode"
							>
								<el-option v-for="item in embeddingModelList" :key="item.id" :label="item.name" :value="item.name" />
							</el-select>
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.summaryModel')" prop="summaryModel">
							<el-select v-model="form.summaryModel" :placeholder="t('knowledgeAiDataset.selectASummaryModel')" clearable filterable>
								<el-option v-for="item in chatModelList" :key="item.id" :label="item.name" :value="item.name" />
							</el-select>
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item prop="parseModel">
							<template #label>
								{{ t('knowledgeAiDataset.parsingModel') }}
								<tip :content="t('knowledgeAiDataset.selectAVisionModelOrDedicatedParsingModelToParsePdfsImages')" />
							</template>
							<el-select v-model="selectedParseModelId" :placeholder="t('knowledgeAiDataset.selectAParsingModel')" clearable filterable>
								<el-option
									v-for="item in parseModelList"
									:key="item.id"
									:label="`${parseModelTypeLabelMap[item.modelType]} / ${item.name}`"
									:value="item.id"
								/>
							</el-select>
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.rerankingModel')" prop="rerankerModel">
							<template #label>
								{{ t('knowledgeAiDataset.rerankingModel') }}
								<tip :content="t('knowledgeAiDataset.ifNoRerankingModelIsSelectedTheServerUsesTheDefaultReranking')" />
							</template>
							<el-select v-model="form.rerankerModel" :placeholder="t('knowledgeAiDataset.selectARerankingModel')" clearable filterable>
								<el-option v-for="item in rerankerModelList" :key="item.id" :label="item.name" :value="item.name" />
							</el-select>
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.decisionModel')" prop="decisionModel">
							<template #label>
								{{ t('knowledgeAiDataset.decisionModel') }}
								<tip :content="t('knowledgeAiDataset.optionalSelectAModelToEnableRagChunkFilteringForThisKnowledge')" />
							</template>
							<el-select v-model="form.decisionModel" :placeholder="t('knowledgeAiDataset.disableDecisionModel')" clearable filterable>
								<el-option v-for="item in decisionModelList" :key="item.id" :label="item.name" :value="item.name" />
							</el-select>
						</el-form-item>
					</el-col>
				</el-row>

				<el-divider content-position="left"> {{ t('knowledgeAiDataset.retrievalSettings') }} </el-divider>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.conversationTurns')" prop="multiRound">
							<template #label>
								{{ t('knowledgeAiDataset.conversationTurns') }} <tip :content="t('knowledgeAiDataset.setTo0ToDisableConversationHistory')" />
							</template>
							<el-input-number v-model="form.multiRound" :min="0" :max="5" :step="1" class="w-full" />
						</el-form-item>
					</el-col>

					<el-col :span="12">
						<el-form-item prop="topK">
							<template #label>
								{{ t('knowledgeAiDataset.maximumMatches') }} <tip :content="t('knowledgeAiDataset.maximumNumberOfResultsFromTheVectorDatabase')" />
							</template>
							<el-input-number v-model="form.topK" :min="1" :max="5" :step="1" class="w-full" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item prop="fragmentSize">
							<template #label>
								{{ t('knowledgeAiDataset.chunkSize') }}
								<tip :content="t('knowledgeAiDataset.chunkSizeDependsOnModelCapabilitiesLargerChunksCanTheoreticallyImproveAccuracy')" />
							</template>
							<el-input-number v-model="form.fragmentSize" :min="500" :max="9999" :step="1" class="w-full" />
						</el-form-item>
					</el-col>

					<el-col :span="12">
						<el-form-item prop="score">
							<template #label>
								{{ t('knowledgeAiDataset.matchThreshold') }}
								<tip :content="t('knowledgeAiDataset.vectorSimilarityThresholdAValueOfAtLeast50IsRecommended')" />
							</template>
							<el-slider v-model="form.score" :step="10" :min="10" :max="90" :format-tooltip="(value: number) => value + '%'" show-stops />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item prop="webSearchFlag">
							<template #label>
								{{ t('knowledgeAiDataset.webSearch') }}
								<tip :content="t('knowledgeAiDataset.searchTheWebBeforeCallingTheModelIfTheKnowledgeBaseReturns')" />
							</template>
							<el-switch
								v-model="form.webSearchFlag"
								:active-value="'1'"
								:inactive-value="'0'"
								:loading="webSearchModelChecking"
								@change="handleWebSearchFlagChange"
							/>
						</el-form-item>
					</el-col>

					<el-col :span="12">
						<el-form-item prop="emptyDesc">
							<template #label>
								{{ t('knowledgeAiDataset.noMatchMessage') }} <tip :content="t('knowledgeAiDataset.messageReturnedWhenNoMatchesAreFound')" />
							</template>
							<el-input v-model="form.emptyDesc" :placeholder="t('knowledgeAiDataset.enterADescription')" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-divider content-position="left"> {{ t('knowledgeAiDataset.processingOptions') }} </el-divider>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.documentSummary')" prop="preSummary">
							<el-switch v-model="form.preSummary" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item :label="t('knowledgeAiDataset.conversationCompression')" prop="preCompress">
							<el-switch v-model="form.preCompress" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item prop="standardFlag">
							<template #label>
								{{ t('knowledgeAiDataset.annotatedAnswers') }} <tip :content="t('knowledgeAiDataset.returnCorrectedAnnotatedAnswersDirectly')" />
							</template>
							<el-switch v-model="form.standardFlag" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item prop="aiTagFlag">
							<template #label>
								{{ t('knowledgeAiDataset.automaticTags') }}
								<tip :content="t('knowledgeAiDataset.enableTagsForKnowledgeBasesAndDocumentsToSupportClassificationAndRetrieval')" />
							</template>
							<el-switch v-model="form.aiTagFlag" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
				</el-row>

				<el-row :gutter="30" class="mb-6">
					<el-col :span="12">
						<el-form-item prop="similarQuestionFlag">
							<template #label>
								{{ t('knowledgeAiDataset.relatedQuestions') }}
								<tip :content="t('knowledgeAiDataset.show35RelatedQuestionsBelowAiResponsesToSupportFollowUp')" />
							</template>
							<el-switch v-model="form.similarQuestionFlag" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
					<el-col :span="12">
						<el-form-item prop="ragTraceFlag">
							<template #label>
								{{ t('knowledgeAiDataset.executionTrace') }}
								<tip :content="t('knowledgeAiDataset.viewRagRetrievalRerankingAndModelProcessingInRealTimeOnThe')" />
							</template>
							<el-switch v-model="form.ragTraceFlag" :active-value="'1'" :inactive-value="'0'" />
						</el-form-item>
					</el-col>
				</el-row>
			</div>

			<!-- Security Configuration Tab -->
			<div v-show="activeTab === 'security'" class="px-2 dataset-security">
				<el-form-item prop="publicFlag" label-position="top">
					<template #label>
						对外服务
						<tip content="开启后允许匿名访问，保存时将清空内部可见范围；关闭后仅允许内部登录用户按可见范围访问。" />
					</template>
					<el-radio-group v-model="form.publicFlag" class="dataset-access-mode" aria-label="对外服务">
						<el-radio-button value="0">不对外服务</el-radio-button>
						<el-radio-button value="1">对外服务</el-radio-button>
					</el-radio-group>
				</el-form-item>
				<el-form-item v-show="form.publicFlag === '1'" prop="publicPassword" label-position="top">
					<template #label>
						对外服务密码
						<tip content="编辑时留空保留已有密码。密码不代表组织身份，也不能绕过文档权限。" />
					</template>
					<el-input v-model="form.publicPassword" type="password" show-password placeholder="请输入对外服务密码" />
				</el-form-item>
				<el-form-item v-show="form.publicFlag !== '1'" prop="visibleUsers" label-position="top">
					<template #label>
						可见范围
						<tip content="仅在调用知识库时进行过滤，根据登录 Token 对应的用户身份匹配。部门、岗位、人员、角色满足任意一项即可；部门不含子部门。未选择时不限制内部用户，匿名访问（含匿名 AI Flow）仍被拒绝。" />
					</template>
					<org-selector v-model="form.visibleUsers" :multiple="true" :selectSelf="true" />
				</el-form-item>
				<el-divider />
				<el-form-item prop="sensitiveFlag" label-position="top">
					<template #label>
						敏感词检测
						<tip content="开启后检测输入内容中的敏感词，命中时返回敏感词提示。" />
					</template>
					<el-switch v-model="form.sensitiveFlag" active-value="1" inactive-value="0" />
				</el-form-item>
				<el-form-item prop="sensitiveMsg" label-position="top">
					<template #label>
						敏感词提示
						<tip content="命中敏感词时返回的文案。" />
					</template>
					<el-input v-model="form.sensitiveMsg" type="textarea" :rows="4" maxlength="255" placeholder="请输入敏感词提示" />
				</el-form-item>
				<el-form-item prop="footer" label-position="top">
					<template #label>
						页脚
						<tip content="显示在知识库对话页面底部的文字，支持 HTML 语法。" />
					</template>
					<el-input v-model="form.footer" type="textarea" maxlength="255" :rows="4" placeholder="请输入页脚" />
				</el-form-item>
			</div>

			<!-- Semantic Configuration Tab -->
			<div v-show="activeTab === 'tags'" class="px-2">
				<template v-if="form.aiTagFlag === '1'">
					<el-row :gutter="30" class="mt-8 mb-6">
						<el-col :span="24">
							<el-form-item prop="tags">
								<template #label>
									{{ t('knowledgeAiDataset.knowledgeBaseTags') }}
									<tip :content="t('knowledgeAiDataset.addTagsToOrganizeAndSearchTheKnowledgeBase')" />
								</template>
								<tag-list v-model="form.tags" :button-text="t('knowledgeAiDataset.addTag')" tag-type="primary" />
							</el-form-item>
						</el-col>
					</el-row>

					<el-divider border-style="dashed" />
				</template>

				<el-row :gutter="30" class="mb-6" :class="form.aiTagFlag === '1' ? '' : 'mt-8'">
					<el-col :span="12">
						<el-form-item prop="terminologyIds">
							<template #label>
								{{ t('knowledgeAiDataset.synonymTerms') }}
								<tip :content="t('knowledgeAiDataset.selectSynonymGroupsToRetrieveAdditionalMatchesIfNoGroupsAreSelected')" />
							</template>
							<el-select
								v-model="form.terminologyIds"
								:placeholder="t('knowledgeAiDataset.selectSynonymTerms')"
								multiple
								filterable
								collapse-tags
								collapse-tags-tooltip
								:max-collapse-tags="3"
								style="width: 100%"
								:loading="terminologyLoading"
								remote
								:remote-method="searchTerminologies"
								:clearable="true"
							>
								<el-option v-for="terminology in terminologyList" :key="terminology.termId" :label="terminology.word" :value="terminology.termId">
									<span>{{ terminology.word }}</span>
									<span style="float: right; color: #8492a6; font-size: 13px">{{ terminology.description }}</span>
								</el-option>
							</el-select>
						</el-form-item>
					</el-col>
				</el-row>
			</div>
		</el-form>
		<template #footer>
			<span class="dialog-footer dataset-footer">
				<el-button :disabled="loading" @click="visible = false">取消</el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading || webSearchModelChecking">保存</el-button>
			</span>
		</template>
	</el-drawer>
</template>

<script setup lang="ts" name="AiDatasetDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

// import { useDict } from '/@/hooks/dict'; // Removed as it's unused
import { useMessage } from '/@/hooks/message';
import { getDetails, addObj, putObj, validateName } from '/@/api/knowledge/aiDataset';
import { fetchListAll } from '/@/api/knowledge/aiTerminology';
import { list as aiModelList } from '/@/api/knowledge/aiModel';
import { list } from '/@/api/knowledge/aiEmbedStore';
import { rule } from '/@/utils/validate';
import { AiModelType, isChatVisionEnabled, isModelMultimodalConfigured } from '/@/utils/aiModel';
import OrgSelector from '/@/components/OrgSelector/index.vue';
import TagList from '/@/components/TagList/index.vue';

const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
const activeTab = ref('basic'); // Added for tab management

// 编辑模式：知识库模式、向量库、向量模型不可修改
const isEditMode = computed(() => !!form.id);

// 抽屉标题
const drawerTitle = computed(() => {
	if (form.id) return t('knowledgeAiDataset.editKnowledgeBase');
	return t('knowledgeAiDataset.createKnowledgeBase');
});

// 提交表单数据
const form = reactive({
	id: '',
	name: '',
	avatarUrl: '',
	description: '',
	units: '0',
	fileSize: '0',
	multiRound: 3,
	topK: 2,
	score: 40,
	fragmentSize: 1000,
	sortOrder: 1,
	knowledgeMode: '0', // 知识库模式: 0-通用模式, 1-客服模式
	webSearchFlag: '0',
	emptyDesc: '知识库未匹配相关问题，请重新提问',
	sensitiveFlag: '1',
	preSummary: '0',
	preCompress: '0',
	sensitiveMsg: '您输入内容包含敏感词，请重新输入',
	publicFlag: '1',
	publicPassword: '' as string | undefined, // Allow undefined for publicPassword
	standardFlag: '0',
	aiTagFlag: '1', // AI标签开关，默认开启
	similarQuestionFlag: '1', // 相似问题开关，默认开启
	ragTraceFlag: '0', // RAG 执行溯源开关，默认关闭
	welcomeMsg: '',
	footer: '',
	embeddingModel: '',
	summaryModel: '',
	storeId: '',
	rerankerModel: '',
	decisionModel: '',
	parseModelType: '',
	parseModel: '',
	tags: [] as string[], // 知识库标签
	terminologyIds: [] as string[], // 关联同义词术语
	visibleUsers: [] as Array<any>, // 可见范围用户列表
});

// 同义词术语列表
const terminologyList = ref<Array<any>>([]);
const terminologyLoading = ref(false);

// 加载同义词术语列表
const loadTerminologyList = async (keyword?: string) => {
	try {
		terminologyLoading.value = true;
		const { data } = await fetchListAll({ word: keyword });
		terminologyList.value = data || [];
	} catch {
		useMessage().error(t('knowledgeAiDataset.cannotLoadSynonymTerms'));
	} finally {
		terminologyLoading.value = false;
	}
};

// 搜索同义词术语
const searchTerminologies = (keyword: string) => {
	loadTerminologyList(keyword || undefined);
};

// 定义校验规则
const dataRules = computed(() => ({
	name: [
		{ required: true, whitespace: true, message: t('knowledgeAiDataset.theKnowledgeBaseNameIsRequired'), trigger: 'blur' },
		{
			validator: (rule: any, value: any, callback: any) => {
				validateName(rule, value, callback, form.id !== '');
			},
			trigger: 'blur',
		},
	],
	welcomeMsg: [{ required: true, whitespace: true, message: t('knowledgeAiDataset.aWelcomeMessageIsRequired'), trigger: 'blur' }],
	description: [{ validator: rule.overLength, trigger: 'blur' }],
	multiRound: [{ required: true, message: t('knowledgeAiDataset.theConversationTurnCountIsRequired'), trigger: 'blur' }],
	topK: [{ required: true, message: t('knowledgeAiDataset.theConversationTurnCountIsRequired'), trigger: 'blur' }],
	avatarUrl: [{ required: true, message: t('knowledgeAiDataset.aCoverImageIsRequired'), trigger: 'blur' }],
	emptyDesc: [
		{ validator: rule.overLength, trigger: 'blur' },
		{
			required: true,
			message: t('knowledgeAiDataset.aMessageIsRequired'),
			trigger: 'blur',
		},
	],
	sensitiveMsg: [
		{ validator: rule.overLength, trigger: 'blur' },
		{
			required: true,
			message: t('knowledgeAiDataset.aMessageIsRequired'),
			trigger: 'blur',
		},
	],
	embeddingModel: [{ required: true, message: t('knowledgeAiDataset.selectAnEmbeddingModel'), trigger: 'change' }],
	summaryModel: [{ required: true, message: t('knowledgeAiDataset.selectASummaryModel'), trigger: 'change' }],
	parseModel: [
		{
			required: true,
			validator: (_rule: any, value: string, callback: any) => {
				if (!parseModelList.value.length) {
					callback(new Error(t('knowledgeAiDataset.configureAVisionModelOrParsingModelFirst')));
					return;
				}
				if (!form.parseModelType || !value || !selectedParseModelId.value) {
					callback(new Error(t('knowledgeAiDataset.selectAParsingModel')));
					return;
				}
				callback();
			},
			trigger: 'change',
		},
	],
	rerankerModel: [
		{
			validator: rule.overLength,
			trigger: 'blur',
		},
	],
}));

type AiModelOption = { id: string; name: string };
type AiModelRecord = AiModelOption & { provider: string; modelType: AiModelType; modelName: string; extData?: string };
type ParseModelType = AiModelType.Chat | AiModelType.Parse;
type ParseModelOption = AiModelOption & { modelType: ParseModelType };

const parseModelTypes: ParseModelType[] = [AiModelType.Chat, AiModelType.Parse];
const supportedParseModelNames = ['mineru', 'ppocr', 'docling', 'knowhere'];
const parseModelTypeLabelMap = computed<Record<ParseModelType, string>>(() => ({
	[AiModelType.Chat]: t('knowledgeAiDataset.vision'),
	[AiModelType.Parse]: t('knowledgeAiDataset.parsing'),
}));

const embeddingModelList = ref<Array<AiModelOption>>([]);
const chatModelList = ref<Array<AiModelOption>>([]);
const storeList = ref<Array<{ storeId: string; name: string }>>([]);
const rerankerModelList = ref<Array<AiModelOption>>([]);
const decisionModelList = ref<Array<AiModelOption>>([]);
const parseModelList = ref<Array<ParseModelOption>>([]);
const webSearchModelChecking = ref(false);

const selectedParseModelId = computed<string>({
	get() {
		return parseModelList.value.find((item) => item.modelType === form.parseModelType && item.name === form.parseModel)?.id || '';
	},
	set(value) {
		const selected = parseModelList.value.find((item) => item.id === value);
		form.parseModelType = selected?.modelType || '';
		form.parseModel = selected?.name || '';
	},
});

async function handleWebSearchFlagChange(value: string) {
	if (value !== '1') {
		return;
	}

	webSearchModelChecking.value = true;
	try {
		const { data } = await aiModelList({ modelType: AiModelType.Search });
		if (!Array.isArray(data) || data.length === 0) {
			form.webSearchFlag = '0';
			useMessage().warning(t('knowledgeAiDataset.configureASearchServiceModelInAiModelsFirst'));
		}
	} catch (error) {
		form.webSearchFlag = '0';
		useMessage().error(t('knowledgeAiDataset.cannotCheckTheSearchServiceModelConfiguration'));
	} finally {
		webSearchModelChecking.value = false;
	}
}

async function loadAiModelList() {
	try {
		const [embeddingResponse, chatResponse, rerankerResponse, parseResponse, decisionResponse] = await Promise.all([
			aiModelList({ modelType: AiModelType.Embedding }),
			aiModelList({ modelType: [AiModelType.Chat, AiModelType.Reason] }),
			aiModelList({ modelType: AiModelType.Reranker }),
			aiModelList({ modelType: parseModelTypes }),
			aiModelList({ modelType: AiModelType.Decision }),
		]);

		embeddingModelList.value = embeddingResponse.data
			.filter((item: AiModelRecord) => !isModelMultimodalConfigured(item.extData, item.provider, item.modelName, item.modelType))
			.map((item: AiModelRecord) => ({
				id: item.id,
				name: item.name,
			}));

		chatModelList.value = chatResponse.data.map((item: AiModelRecord) => ({
			id: item.id,
			name: item.name,
		}));

		rerankerModelList.value = rerankerResponse.data.map((item: any) => ({
			id: item.id,
			name: item.name,
		}));

		decisionModelList.value = decisionResponse.data.map((item: AiModelRecord) => ({
			id: item.id,
			name: item.name,
		}));

		parseModelList.value = parseResponse.data.flatMap((item: AiModelRecord): ParseModelOption[] => {
			if (item.modelType === AiModelType.Chat && isChatVisionEnabled(item.extData)) {
				return [{ id: item.id, name: item.name, modelType: AiModelType.Chat }];
			}
			if (item.modelType === AiModelType.Parse && supportedParseModelNames.includes(item.modelName)) {
				return [{ id: item.id, name: item.name, modelType: AiModelType.Parse }];
			}
			return [];
		});

		// Set default values if lists are not empty
		if (embeddingModelList.value.length > 0 && !form.embeddingModel) {
			form.embeddingModel = embeddingModelList.value[0].name;
		}
		if (chatModelList.value.length > 0 && !form.summaryModel) {
			form.summaryModel = chatModelList.value[0].name;
		}
		if (rerankerModelList.value.length > 0 && !form.rerankerModel) {
			form.rerankerModel = rerankerModelList.value[0].name;
		}
		setDefaultParseModel();
	} catch (error) {
		useMessage().error(t('knowledgeAiDataset.cannotLoadAiModels'));
	}
}

function setDefaultParseModel() {
	const selectedModel = parseModelList.value.find((item) => item.modelType === form.parseModelType && item.name === form.parseModel);
	if (selectedModel) {
		return;
	}

	const defaultModel = parseModelList.value[0];
	form.parseModelType = defaultModel?.modelType || '';
	form.parseModel = defaultModel?.name || '';
}

// 初始化表单数据
const getAiDatasetData = (id: string) => {
	// 获取数据
	loading.value = true;
	getDetails({ id })
		.then((res: any) => {
			Object.assign(form, res.data);
			form.publicPassword = '';
			form.visibleUsers = res.data?.visibleUsers || [];
			// 后端未配置时返回 null，归一为空数组避免多选控件异常
			form.terminologyIds = res.data?.terminologyIds || [];
			form.ragTraceFlag = res.data?.ragTraceFlag ?? '0';
		})
		.finally(() => {
			loading.value = false;
		});
};

// Modify the openDialog function
const openDialog = async (id?: string, mode?: string) => {
	visible.value = true;
	form.id = '';

	// Reset form data
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// Load the collection list and AI model list
	await loadAiModelList();

	// 加载同义词术语列表
	loadTerminologyList();

	// 初始化向量库列表
	const { data } = await list();
	storeList.value = data;

	// Get aiDataset information
	if (id) {
		form.id = id;
		getAiDatasetData(id);
	} else {
		// Set default values for new records
		if (embeddingModelList.value.length > 0) {
			form.embeddingModel = embeddingModelList.value[0].name;
		}
		if (chatModelList.value.length > 0) {
			form.summaryModel = chatModelList.value[0].name;
		}
		if (rerankerModelList.value.length > 0) {
			form.rerankerModel = rerankerModelList.value[0].name;
		}
		setDefaultParseModel();
		// 设置预选的知识库模式
		if (mode !== undefined) {
			form.knowledgeMode = mode;
		}
	}
};

// 提交
const onSubmit = async () => {
	if (webSearchModelChecking.value) {
		useMessage().warning(t('knowledgeAiDataset.checkingTheSearchServiceModelPleaseWait'));
		return;
	}

	try {
		await dataFormRef.value.validate();

		const data = { ...form, storeId: form.storeId || null };
		if (data.publicFlag === '1') data.visibleUsers = [];
		if (data.publicFlag !== '1' || (data.id && !data.publicPassword)) {
			delete data.publicPassword;
		}

		loading.value = true;
		form.id ? await putObj(data) : await addObj(data);

		useMessage().success(form.id ? t('knowledgeAiDataset.changesSaved') : t('knowledgeAiDataset.added'));
		visible.value = false;
		emit('refresh');
	} catch (invalidFields: any) {
		if (invalidFields && Object.keys(invalidFields).length > 0) {
			const errorFields: string[] = Object.keys(invalidFields);

			const tabFields: Record<string, string[]> = {
				basic: ['name', 'avatarUrl', 'description', 'welcomeMsg', 'sortOrder', 'knowledgeMode'],
				advanced: [
					'storeId',
					'embeddingModel',
					'summaryModel',
					'parseModel',
					'multiRound',
					'topK',
					'fragmentSize',
					'score',
					'webSearchFlag',
					'emptyDesc',
					'preSummary',
					'preCompress',
					'standardFlag',
					'aiTagFlag',
					'ragTraceFlag',
					'rerankerModel',
				],
				security: ['publicFlag', 'publicPassword', 'visibleUsers', 'sensitiveFlag', 'sensitiveMsg', 'footer'],
				tags: ['tags', 'terminologyIds'],
			};

			for (const [tab, fieldsInTab] of Object.entries(tabFields)) {
				const firstErrorField = fieldsInTab.find((field) => errorFields.includes(field));
				if (firstErrorField) {
					activeTab.value = tab;
					// 等待选项卡显示后再滚动，避免定位到隐藏字段。
					await nextTick();
					dataFormRef.value.scrollToField(firstErrorField);
					useMessage().warning(invalidFields[firstErrorField]?.[0]?.message || t('knowledgeAiDataset.checkTheFieldsMarkedInRed'));
					break;
				}
			}
		}
	} finally {
		loading.value = false;
	}
};

// 暴露变量
defineExpose({
	openDialog,
});
</script>

<style scoped>
.dataset-security :deep(.el-form-item) {
	margin-bottom: 24px;
}
.dataset-access-mode {
	display: flex;
	width: 100%;
}
.dataset-access-mode :deep(.el-radio-button) {
	flex: 1;
}
.dataset-access-mode :deep(.el-radio-button__inner) {
	width: 100%;
}
.dataset-footer {
	display: flex;
	justify-content: flex-end;
	flex-wrap: wrap;
	gap: 12px;
}
.dataset-footer :deep(.el-button + .el-button) {
	margin-left: 0;
}
</style>
