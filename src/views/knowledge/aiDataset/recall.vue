<template>
	<el-drawer v-model="visible" :title="t('knowledgeAiDataset.retrievalTest')" size="72%">
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="auto" v-loading="loading">
			<el-row>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('knowledgeAiDataset.knowledgeBaseName')">
						<el-input :placeholder="dataset?.name" disabled />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('knowledgeAiDataset.resultLimit')" prop="topK">
						<el-input-number v-model="form.topK" :min="1" :max="10" :step="1" />
					</el-form-item>
				</el-col>
			</el-row>
			<el-row>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('knowledgeAiDataset.fullTextSearch')" prop="fullTextSearch">
						<el-radio-group v-model="form.fullTextSearch">
							<el-radio v-for="(item, index) in yes_no_type" :key="index" :value="item.value" border>{{ item.label }}</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('knowledgeAiDataset.reranking')" prop="reRanking">
						<el-radio-group v-model="form.reRanking">
							<el-radio v-for="(item, index) in yes_no_type" :key="index" :value="item.value" border>{{ item.label }}</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
			</el-row>
			<el-row>
				<el-col :span="24" class="mb20">
					<el-form-item :label="t('knowledgeAiDataset.question')" prop="content">
						<el-input
							v-model="form.content"
							type="textarea"
							:placeholder="t('knowledgeAiDataset.enterAQuestionToTestRetrieval')"
							maxlength="1024"
							show-word-limit
							:rows="4"
						/>
					</el-form-item>
				</el-col>
			</el-row>

			<div class="mb-3 mt-1 flex items-center gap-3">
				<h2 class="m-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('knowledgeAiDataset.retrievalResults') }}</h2>
				<span class="text-sm text-[var(--el-text-color-secondary)]">{{ tableData.length }}</span>
				<div class="h-px flex-1 bg-[var(--el-border-color-lighter)]"></div>
			</div>

			<RecallResultPanel
				v-if="tableData.length"
				:results="tableData"
				:selected-slice-id="selectedSliceId"
				:query="form.content"
				@select="selectedSliceId = $event"
			/>

			<el-empty v-else :image-size="72" :description="t('knowledgeAiDataset.enterAQuestionToTestRetrieval2')" />
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeAiDataset.cancel') }} </el-button>
				<el-button type="primary" @click="handleTest" :disabled="loading || !form.content"> {{ t('knowledgeAiDataset.test') }} </el-button>
			</span>
		</template>
	</el-drawer>
</template>

<script setup lang="ts" name="AiDatasetRecall">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import type { AiSliceRecallResult } from '/@/api/knowledge/aiSlice';
import { fetchRecall } from '/@/api/knowledge/aiSlice';
import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import RecallResultPanel from './components/RecallResultPanel.vue';

interface RecallParams {
	datasetId: string;
	content: string;
	topK: number;
	fullTextSearch: boolean;
	reRanking: boolean;
}

interface FormState {
	datasetId: string;
	content: string;
	topK: number;
	fullTextSearch: string;
	reRanking: string;
}

interface DatasetSummary {
	id: string;
	name: string;
}

const visible = ref(false);
const loading = ref(false);
const tableData = ref<AiSliceRecallResult[]>([]);
const selectedSliceId = ref<string | number>();
const dataset = ref<DatasetSummary>();
const { yes_no_type } = useDict('yes_no_type');

const form = reactive<FormState>({
	datasetId: '',
	content: '',
	topK: 5,
	fullTextSearch: '1',
	reRanking: '1',
});

const dataRules = computed(() => ({
	content: [{ required: true, message: t('knowledgeAiDataset.enterAQuestion'), trigger: 'blur' }],
}));

function openDialog(datasetVal: DatasetSummary): void {
	visible.value = true;
	form.datasetId = datasetVal.id;
	dataset.value = datasetVal;
	resetForm();
}

function resetForm(): void {
	form.content = '';
	tableData.value = [];
	selectedSliceId.value = undefined;
}

async function handleTest(): Promise<void> {
	if (!form.content) {
		useMessage().warning(t('knowledgeAiDataset.enterAQuestion'));
		return;
	}

	loading.value = true;
	try {
		const { data } = await fetchRecall({
			datasetId: form.datasetId,
			content: form.content,
			topK: form.topK,
			fullTextSearch: form.fullTextSearch === '1',
			reRanking: form.reRanking === '1',
		} as RecallParams);

		tableData.value = data || [];
		selectedSliceId.value = tableData.value[0]?.sliceId;
		if (!data?.length) useMessage().warning(t('knowledgeAiDataset.noResults'));
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataset.operationFailed'));
		tableData.value = [];
		selectedSliceId.value = undefined;
	} finally {
		loading.value = false;
	}
}

defineExpose({ openDialog });
</script>

<style lang="scss" scoped>
:deep(.el-drawer__body) {
	padding: 20px;
	overflow: auto;
}
</style>
