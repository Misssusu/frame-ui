<template>
	<div class="h-full flex flex-col">
		<!-- 头部区域 -->
		<div class="flex items-center justify-between pb-4 border-b border-gray-100 mb-4">
			<div class="flex items-center gap-3">
				<button
					v-if="!isPreview"
					class="flex items-center gap-1 px-3 py-1.5 text-sm text-white bg-primary border border-primary rounded-md cursor-pointer transition-all duration-200 hover:bg-primary-light-3 hover:border-primary-light-3"
					@click="handleAddMarker"
				>
					<el-icon class="text-sm"><Plus /></el-icon>
					<span> {{ t('knowledgeOcr.newMarker') }} </span>
				</button>
				<ModelList v-if="isPreview" :model-type="AiModelType.Chat" :support-json="true" />
			</div>
			<!-- 高级解析开关 -->
			<div v-if="isPreview" class="flex items-center gap-2">
				<span class="text-xs text-gray-400"> {{ t('knowledgeOcr.quick') }} </span>
				<el-switch v-model="higherAnalyze" :active-value="'1'" :inactive-value="'0'" @change="handleHigherAnalyzeChange" />
				<span class="text-xs text-gray-400"> {{ t('knowledgeOcr.advanced') }} </span>
			</div>
		</div>

		<!-- 卡片列表区域 -->
		<div class="flex-1 overflow-y-auto flex flex-col gap-3">
			<div v-if="markerList.length === 0" class="text-center py-10 px-5 text-gray-400">
				<p class="m-0 text-sm">{{ t('knowledgeOcr.noMarkers') }}</p>
				<p v-if="!isPreview" class="mt-2 m-0 text-xs text-gray-300">{{ t('knowledgeOcr.useTheButtonAboveToAddAMarker') }}</p>
			</div>

			<div
				v-for="(marker, index) in markerList"
				:key="marker.id"
				class="bg-gray-50 border border-gray-100 rounded-lg p-3 cursor-pointer transition-all duration-200 hover:bg-gray-100 hover:border-gray-200"
				@dblclick="handleRowDblClick(marker)"
			>
				<div class="flex items-center gap-2.5 mb-2">
					<span class="w-5.5 h-5.5 flex items-center justify-center bg-gray-700 text-white text-xs font-semibold rounded">{{ index + 1 }}</span>
					<span class="flex-1 text-sm font-medium text-gray-700 font-mono">{{ marker.name }}</span>
					<button
						v-if="!isPreview"
						class="w-6 h-6 flex items-center justify-center bg-transparent border-0 text-gray-300 cursor-pointer rounded transition-all duration-200 hover:bg-white hover:text-red-500"
						@click.stop="handleDelete(marker)"
					>
						<el-icon class="text-sm"><Delete /></el-icon>
					</button>
				</div>
				<div class="pl-8">
					<p class="m-0 text-sm text-gray-600 leading-relaxed break-all">{{ isPreview ? marker.markedValue || '—' : marker.description || '—' }}</p>
				</div>
			</div>
		</div>

		<!-- 新增标记对话框 -->
		<el-dialog v-model="dialogVisible" :title="t('knowledgeOcr.newMarker')" width="480px" :close-on-click-modal="false" destroy-on-close>
			<el-form :model="form" :rules="rules" ref="formRef" label-width="70px">
				<el-form-item :label="t('knowledgeOcr.property')" prop="name">
					<el-input v-model="form.name" :placeholder="t('knowledgeOcr.enterAPropertyNameInLowercaseEnglish')" clearable />
				</el-form-item>
				<el-form-item :label="t('knowledgeOcr.description')" prop="description">
					<el-input
						v-model="form.description"
						type="textarea"
						:rows="3"
						:placeholder="t('knowledgeOcr.enterADescription')"
						show-word-limit
						maxlength="500"
					/>
				</el-form-item>
			</el-form>
			<template #footer>
				<div class="flex justify-end gap-3">
					<el-button @click="dialogVisible = false"> {{ t('knowledgeOcr.cancel') }} </el-button>
					<el-button type="primary" @click="submitForm"> {{ t('knowledgeOcr.confirm') }} </el-button>
				</div>
			</template>
		</el-dialog>

		<!-- 编辑标记对话框 -->
		<el-dialog v-model="editDialogVisible" :title="t('knowledgeOcr.editMarker')" width="480px" :close-on-click-modal="false" destroy-on-close>
			<el-form :model="editForm" :rules="rules" ref="editFormRef" label-width="70px">
				<el-form-item :label="t('knowledgeOcr.property')" prop="name">
					<el-input v-model="editForm.name" :placeholder="t('knowledgeOcr.enterAPropertyNameInLowercaseEnglish')" clearable />
				</el-form-item>
				<el-form-item :label="t('knowledgeOcr.description')" prop="description">
					<el-input
						v-model="editForm.description"
						type="textarea"
						:rows="3"
						:placeholder="t('knowledgeOcr.enterADescription')"
						show-word-limit
						maxlength="500"
					/>
				</el-form-item>
			</el-form>
			<template #footer>
				<div class="flex justify-end gap-3">
					<el-button @click="editDialogVisible = false"> {{ t('knowledgeOcr.cancel') }} </el-button>
					<el-button type="primary" @click="submitEditForm"> {{ t('knowledgeOcr.confirm') }} </el-button>
				</div>
			</template>
		</el-dialog>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Plus, Delete } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { defineAsyncComponent } from 'vue';
import type { FormInstance } from 'element-plus';
import { rule } from '/@/utils/validate';
import { AiModelType } from '/@/utils/aiModel';

const ModelList = defineAsyncComponent(() => import('/@/components/ModelList/index.vue'));

interface Props {
	markerList: Array<any>;
	isPreview: boolean;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	(e: 'removeMarker', id: number): void;
	(e: 'editMarker', marker: any): void;
	(e: 'selectChatModel', model: any): void;
	(e: 'addMarker', marker: any): void;
	(e: 'higherAnalyzeChange', value: string): void;
}>();

const dialogVisible = ref(false);
const formRef = ref<FormInstance>();
const form = ref({
	name: '',
	description: '',
});

// 高级解析开关状态
const higherAnalyze = ref('0');

const rules = computed(() => ({
	name: [
		{ required: true, message: t('knowledgeOcr.enterAPropertyName'), trigger: 'blur' },
		{ validator: rule.overLength, trigger: 'blur' },
		{ validator: rule.validatorLowercase, trigger: 'blur' },
	],
	description: [
		{ required: true, whitespace: true, message: t('knowledgeOcr.enterADescription'), trigger: 'blur' },
		{ validator: rule.overLength, trigger: 'blur' },
	],
}));

function handleAddMarker() {
	dialogVisible.value = true;
	form.value = {
		name: '',
		description: '',
	};
}

function submitForm() {
	if (!formRef.value) return;

	formRef.value.validate((valid) => {
		if (valid) {
			const newMarker = {
				id: Date.now(),
				label: (props.markerList.length + 1).toString(),
				name: form.value.name,
				description: form.value.description,
			};

			emit('addMarker', newMarker);
			dialogVisible.value = false;
			ElMessage.success(t('knowledgeOcr.markerAdded'));
		}
	});
}

function handleDelete(row: any) {
	ElMessageBox.confirm(t('knowledgeOcr.deleteThisMarker'), t('knowledgeOcr.message'), {
		confirmButtonText: t('knowledgeOcr.confirm2'),
		cancelButtonText: t('knowledgeOcr.cancel'),
		type: 'warning',
	}).then(() => {
		emit('removeMarker', row.id);
		ElMessage.success(t('knowledgeOcr.deleted'));
	});
}

// 编辑相关
const editDialogVisible = ref(false);
const editFormRef = ref<FormInstance>();
const editForm = ref({
	id: '',
	label: '',
	name: '',
	description: '',
});

function handleRowDblClick(row: any) {
	if (props.isPreview) return;

	editForm.value = {
		id: row.id,
		label: row.label,
		name: row.name,
		description: row.description,
	};
	editDialogVisible.value = true;
}

function submitEditForm() {
	if (!editFormRef.value) return;

	editFormRef.value.validate((valid) => {
		if (valid) {
			emit('editMarker', { ...editForm.value });
			editDialogVisible.value = false;
			ElMessage.success(t('knowledgeOcr.changesSaved'));
		}
	});
}

function handleHigherAnalyzeChange(value: string) {
	emit('higherAnalyzeChange', value);
}
</script>

<style scoped lang="scss">
/* Deep selectors for Element Plus Dialog - MUST preserve */
:deep(.el-dialog) {
	border-radius: 8px;
}

:deep(.el-dialog__header) {
	padding: 16px 20px;
	border-bottom: 1px solid #f0f0f0;
	margin: 0;
}

:deep(.el-dialog__body) {
	padding: 20px;
}

:deep(.el-dialog__footer) {
	padding: 12px 20px;
	border-top: 1px solid #f0f0f0;
}
</style>
