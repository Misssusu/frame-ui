<template>
	<div class="manual-qa-form">
		<el-row :gutter="24" class="mb-4">
			<el-col :span="24">
				<el-form-item :label="t('knowledgeAiDocument.question')" prop="manualQa.question" class="dark:text-gray-300" required>
					<el-input
						v-model="form.question"
						type="textarea"
						:rows="2"
						maxlength="500"
						show-word-limit
						:placeholder="t('knowledgeAiDocument.enterAQuestion')"
					/>
				</el-form-item>
			</el-col>
		</el-row>

		<el-row :gutter="24" class="mb-4">
			<el-col :span="24">
				<el-form-item :label="t('knowledgeAiDocument.answer')" prop="manualQa.answer" class="dark:text-gray-300" required>
					<el-input
						v-model="form.answer"
						type="textarea"
						:rows="4"
						maxlength="5000"
						show-word-limit
						:placeholder="t('knowledgeAiDocument.enterAnAnswer')"
					/>
				</el-form-item>
			</el-col>
		</el-row>

		<el-row :gutter="24" class="mb-4">
			<el-col :span="24">
				<el-form-item class="dark:text-gray-300">
					<template #label>
						{{ t('knowledgeAiDocument.similarQuestions') }} <tip :content="t('knowledgeAiDocument.addAlternativeQuestionsToImproveRetrieval')" />
					</template>
					<div class="w-full">
						<!-- 相似问法列表 -->
						<div v-for="(item, index) in form.similarQuestions" :key="index" class="flex items-center gap-2 mb-2">
							<el-input v-model="form.similarQuestions[index]" :placeholder="t('knowledgeAiDocument.enterASimilarQuestion')" maxlength="500" />
							<el-button type="danger" :icon="Delete" circle size="small" @click="removeSimilarQuestion(index)" />
						</div>

						<!-- 添加按钮和AI生成按钮 -->
						<div class="flex items-center gap-2 mt-2">
							<el-button type="primary" plain size="small" :icon="Plus" @click="addSimilarQuestion" :disabled="form.similarQuestions?.length >= 5">
								{{ t('knowledgeAiDocument.addQuestion') }}
							</el-button>
							<el-button
								type="success"
								plain
								size="small"
								:icon="MagicStick"
								:loading="generating"
								@click="generateSimilarQuestions"
								:disabled="!form.question || form.similarQuestions?.length >= 5"
							>
								{{ t('knowledgeAiDocument.generateWithAi') }}
							</el-button>
						</div>
					</div>
				</el-form-item>
			</el-col>
		</el-row>

		<el-row :gutter="24" class="mb-4">
			<el-col :span="24">
				<el-form-item class="dark:text-gray-300">
					<template #label>
						{{ t('knowledgeAiDocument.answerImages') }} <tip :content="t('knowledgeAiDocument.uploadOneOrMoreImagesRelatedToTheAnswer')" />
					</template>
					<upload-img-paste v-model="imagesString" :limit="5" />
				</el-form-item>
			</el-col>
		</el-row>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { isBlankText, trimText } from '/@/utils/validate';
import { PropType } from 'vue';
import { Delete, Plus, MagicStick } from '@element-plus/icons-vue';
import { generateSimilar } from '/@/api/knowledge/aiSlice';
import { useMessage } from '/@/hooks/message';

interface ManualQaForm {
	question: string;
	answer: string;
	similarQuestions: string[];
	images: string[];
}

const props = defineProps({
	modelValue: {
		type: Object as PropType<ManualQaForm>,
		required: true,
	},
	datasetId: {
		type: [String, Number],
		required: true,
	},
});

const emit = defineEmits(['update:modelValue']);

const generating = ref(false);

const form = computed({
	get: () => props.modelValue,
	set: (val) => emit('update:modelValue', val),
});

// 图片 URL 字符串（用于与上传组件绑定，处理 string[] 与 string 的转换）
const imagesString = computed({
	get: () => (form.value.images || []).join(','),
	set: (val: string) => {
		form.value.images = val ? val.split(',').filter(Boolean) : [];
	},
});

// 添加相似问法
const addSimilarQuestion = () => {
	if (!form.value.similarQuestions) {
		form.value.similarQuestions = [];
	}
	if (form.value.similarQuestions.length >= 5) {
		useMessage().warning(t('knowledgeAiDocument.youCanAddUpTo5SimilarQuestions'));
		return;
	}
	form.value.similarQuestions.push('');
};

// 删除相似问法
const removeSimilarQuestion = (index: number) => {
	form.value.similarQuestions.splice(index, 1);
};

// AI生成相似问法
const generateSimilarQuestions = async () => {
	if (isBlankText(form.value.question)) {
		useMessage().warning(t('knowledgeAiDocument.enterAQuestionFirst'));
		return;
	}

	const currentCount = form.value.similarQuestions?.length || 0;
	if (currentCount >= 5) {
		useMessage().warning(t('knowledgeAiDocument.theMaximumOf5QuestionsWasReached'));
		return;
	}

	try {
		generating.value = true;
		const { data } = await generateSimilar({
			datasetId: props.datasetId,
			question: form.value.question,
			answer: form.value.answer || '',
			count: 5 - currentCount,
		});

		if (data && data.length > 0) {
			// 合并生成的问法，去重
			const existing = new Set(form.value.similarQuestions || []);
			const newQuestions = [...new Set<string>(data.filter((q: unknown) => typeof q === 'string').map(trimText))].filter(
				(q) => q && !existing.has(q)
			);

			if (!form.value.similarQuestions) {
				form.value.similarQuestions = [];
			}

			// 限制不超过5个
			const remainingSlots = 5 - form.value.similarQuestions.length;
			const questionsToAdd = newQuestions.slice(0, remainingSlots);
			form.value.similarQuestions.push(...questionsToAdd);

			useMessage().success(t('knowledgeAiDocument.generatedCountSimilarQuestions', { count: questionsToAdd.length }));
		} else {
			useMessage().warning(t('knowledgeAiDocument.noSimilarQuestionsGeneratedTryAgainLater'));
		}
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDocument.aiGenerationFailed'));
	} finally {
		generating.value = false;
	}
};
</script>

<style scoped>
.manual-qa-form {
	padding: 0 12px;
}
</style>
