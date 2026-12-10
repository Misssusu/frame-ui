<script setup lang="ts">
import { i18n } from '/@/i18n';

import { reactive, ref } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import { createReport, type ReportForm, type ReportSourceInput, type ReportTheme } from '/@/api/knowledge/aiDataReport';
import { useMessage } from '/@/hooks/message';
import type { ChatReportSelection } from '../ts/useAiDataReportSelection';

interface ReportConfigForm {
	title: string;
	requirementText: string;
	themeCode: ReportTheme;
}

const props = defineProps<{
	dataId: string;
	datasetName?: string;
	modelName: string;
	sources: ChatReportSelection[];
}>();

const emit = defineEmits<{
	(e: 'submitted'): void;
}>();

const visible = ref(false);
const submitting = ref(false);
const formRef = ref<FormInstance>();
const form = reactive<ReportConfigForm>({
	title: '',
	requirementText: '',
	themeCode: 'business-gray',
});
const rules: FormRules<ReportConfigForm> = {
	title: [
		{
			max: 255,
			get message() {
				return i18n.global.t('aiChatUi.theReportTitleMustNotExceed255Characters');
			},
			trigger: 'blur',
		},
	],
	requirementText: [
		{
			max: 1000,
			get message() {
				return i18n.global.t('aiChatUi.additionalRequirementsMustNotExceed1000Characters');
			},
			trigger: 'blur',
		},
	],
};
const themes: Array<{ label: string; value: ReportTheme; dotClass: string }> = [
	{
		get label() {
			return i18n.global.t('aiChatUi.businessGray');
		},
		value: 'business-gray',
		dotClass: 'bg-slate-400',
	},
	{
		get label() {
			return i18n.global.t('aiChatUi.technologyBlue');
		},
		value: 'tech-blue',
		dotClass: 'bg-blue-500',
	},
	{
		get label() {
			return i18n.global.t('aiChatUi.freshGreen');
		},
		value: 'fresh-green',
		dotClass: 'bg-emerald-500',
	},
];

const open = () => {
	if (!props.dataId || props.sources.length === 0) return;
	if (!props.modelName) {
		useMessage().warning(i18n.global.t('aiChatUi.selectAGenerationModelFirst'));
		return;
	}
	Object.assign(form, {
		title: '',
		requirementText: '',
		themeCode: 'business-gray',
	});
	visible.value = true;
};

const toReportSource = (source: ChatReportSelection): ReportSourceInput => ({
	recordId: source.recordId,
	question: source.question,
	answer: source.answer,
	chartType: source.chartType,
	chartOption: source.chartOption,
	createTime: source.createTime,
	rows: source.rows,
});

const submit = async () => {
	if (!(await formRef.value?.validate()) || props.sources.length === 0) return;
	if (!props.modelName) {
		useMessage().warning(i18n.global.t('aiChatUi.selectAGenerationModelFirst'));
		return;
	}
	submitting.value = true;
	try {
		const sources: ReportForm['sources'] = props.sources.map(toReportSource);
		await createReport({
			dataId: props.dataId,
			modelName: props.modelName,
			title: form.title,
			requirementText: form.requirementText,
			themeCode: form.themeCode,
			sources,
		});
		useMessage().success(i18n.global.t('aiChatUi.reportSubmittedOpeningDataReports'));
		visible.value = false;
		emit('submitted');
	} catch (error: any) {
		useMessage().error(error.msg || i18n.global.t('aiChatUi.cannotSubmitReport'));
	} finally {
		submitting.value = false;
	}
};

defineExpose({ open });
</script>

<template>
	<el-drawer v-model="visible" :title="$t('aiChatUi.generateDataReport')" size="560px" destroy-on-close>
		<div class="mb-5 rounded-xl border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
			<div class="flex items-center justify-between gap-3">
				<span class="text-sm text-gray-600 dark:text-gray-300">{{ $t('aiChatUi.selectedQueryResults') }}</span>
				<strong class="text-sm text-gray-900 dark:text-white">{{ $t('aiChatUi.resultsCount', { count: sources.length }) }}</strong>
			</div>
			<small class="mt-1 block text-xs text-gray-500 dark:text-gray-400">{{ datasetName || $t('aiChatUi.currentAIQueryDataset') }}</small>
			<ul class="mt-3.5 max-h-[220px] list-none overflow-y-auto p-0 m-0">
				<li
					v-for="source in sources"
					:key="source.recordId"
					class="flex items-center justify-between gap-3 border-t border-gray-100 py-2.5 dark:border-gray-700"
				>
					<span class="min-w-0 flex-1 truncate text-sm text-gray-800 dark:text-gray-200" :title="source.question">
						{{ source.question }}
					</span>
					<small class="shrink-0 text-xs text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.rowsCount', { count: source.rows?.length || 0 }) }}</small>
				</li>
			</ul>
		</div>

		<el-form ref="formRef" :model="form" :rules="rules" label-position="top">
			<el-form-item :label="$t('aiChatUi.reportTitle')" prop="title">
				<el-input v-model="form.title" maxlength="255" show-word-limit :placeholder="$t('aiChatUi.leaveEmptyToUseTheDatasetName')" />
			</el-form-item>
			<el-form-item :label="$t('aiChatUi.theme')">
				<el-radio-group v-model="form.themeCode" class="flex flex-wrap gap-2">
					<el-radio-button v-for="theme in themes" :key="theme.value" :value="theme.value">
						<span class="inline-flex items-center gap-1.5">
							<span class="inline-block size-2.5 rounded-full" :class="theme.dotClass"></span>
							{{ theme.label }}
						</span>
					</el-radio-button>
				</el-radio-group>
			</el-form-item>
			<el-form-item :label="$t('aiChatUi.additionalRequirements')" prop="requirementText">
				<el-input
					v-model="form.requirementText"
					type="textarea"
					:rows="4"
					maxlength="1000"
					show-word-limit
					:placeholder="$t('aiChatUi.forExampleFocusOnRegionalDifferencesOptional')"
				/>
			</el-form-item>
		</el-form>

		<template #footer>
			<el-button @click="visible = false">{{ $t('aiChatUi.cancel') }}</el-button>
			<el-button type="primary" :loading="submitting" @click="submit">{{ $t('aiChatUi.generateReport') }}</el-button>
		</template>
	</el-drawer>
</template>
