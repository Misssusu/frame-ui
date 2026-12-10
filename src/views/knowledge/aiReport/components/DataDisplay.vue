<template>
	<div class="h-full flex flex-col">
		<!-- 头部区域 -->
		<div class="flex items-center justify-between pb-4 border-b border-base-300/60 mb-4">
			<div class="flex items-center gap-3">
				<button
					class="flex items-center gap-1 px-3 py-1.5 text-sm text-white bg-primary border border-primary rounded-md cursor-pointer transition-all duration-200 hover:bg-primary-light-3 hover:border-primary-light-3"
					@click="handleAddMarker"
				>
					<el-icon class="text-sm"><Plus /></el-icon>
					<span> {{ t('knowledgeAiReport.addMarker') }} </span>
				</button>
			</div>
		</div>

		<!-- 卡片列表区域 -->
		<div class="flex-1 overflow-y-auto flex flex-col gap-3">
			<div v-if="markerList.length === 0" class="text-center py-10 px-5 text-base-content/45">
				<p class="m-0 text-sm">{{ t('knowledgeAiReport.noMarkers') }}</p>
				<p class="mt-2 m-0 text-xs text-base-content/30">{{ t('knowledgeAiReport.useTheButtonAboveToAddAMarker') }}</p>
			</div>

			<div
				v-for="(marker, index) in markerList"
				:key="marker.id"
				class="bg-base-200/60 border border-base-300/50 rounded-lg p-3 cursor-pointer transition-all duration-200 hover:bg-base-200 hover:border-base-300"
				@dblclick="handleRowDblClick(marker)"
			>
				<div class="flex items-center gap-2.5 mb-2">
					<span class="w-5 h-5 flex items-center justify-center bg-neutral text-neutral-content text-xs font-semibold rounded">{{ index + 1 }}</span>
					<span class="flex-1 text-sm font-medium text-base-content/80 font-mono">{{ marker.name }}</span>
					<button
						class="w-6 h-6 flex items-center justify-center bg-transparent border-0 text-base-content/30 cursor-pointer rounded transition-all duration-200 hover:bg-base-100 hover:text-error"
						@click.stop="handleDelete(marker)"
					>
						<el-icon class="text-sm"><Delete /></el-icon>
					</button>
				</div>
				<div class="pl-8">
					<p class="m-0 text-sm text-base-content/65 leading-relaxed break-all">{{ marker.description || '—' }}</p>
				</div>
			</div>
		</div>

		<!-- 新增 / 编辑标记对话框 -->
		<el-dialog
			v-model="dialogVisible"
			:title="isEdit ? t('knowledgeAiReport.editMarker') : t('knowledgeAiReport.addMarker')"
			width="480px"
			:close-on-click-modal="false"
			destroy-on-close
		>
			<el-form :model="form" :rules="rules" ref="formRef" label-width="70px">
				<el-form-item :label="t('knowledgeAiReport.property')" prop="name">
					<el-input v-model="form.name" :placeholder="t('knowledgeAiReport.enterAPropertyNameInLowercaseEnglish')" clearable />
				</el-form-item>
				<el-form-item :label="t('knowledgeAiReport.description')" prop="description">
					<el-input
						v-model="form.description"
						type="textarea"
						:rows="3"
						:placeholder="t('knowledgeAiReport.enterADescription')"
						show-word-limit
						maxlength="500"
					/>
				</el-form-item>
			</el-form>
			<template #footer>
				<div class="flex justify-end gap-3">
					<el-button @click="dialogVisible = false"> {{ t('knowledgeAiReport.cancel') }} </el-button>
					<el-button type="primary" @click="submitForm"> {{ t('knowledgeAiReport.confirm') }} </el-button>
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
import type { FormInstance } from 'element-plus';

interface Props {
	markerList: Array<any>;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	(e: 'removeMarker', id: number): void;
	(e: 'editMarker', marker: any): void;
	(e: 'addMarker', marker: any): void;
}>();

const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref<FormInstance>();
const form = ref({
	id: 0,
	label: '',
	name: '',
	description: '',
});

const rules = computed(() => ({
	name: [{ required: true, whitespace: true, message: t('knowledgeAiReport.enterAPropertyName'), trigger: 'blur' }],
	description: [{ required: true, whitespace: true, message: t('knowledgeAiReport.enterADescription'), trigger: 'blur' }],
}));

function handleAddMarker() {
	isEdit.value = false;
	form.value = {
		id: 0,
		label: '',
		name: '',
		description: '',
	};
	dialogVisible.value = true;
}

function handleRowDblClick(row: any) {
	isEdit.value = true;
	form.value = {
		id: row.id,
		label: row.label,
		name: row.name,
		description: row.description,
	};
	dialogVisible.value = true;
}

function submitForm() {
	if (!formRef.value) return;

	formRef.value.validate((valid) => {
		if (!valid) return;

		if (isEdit.value) {
			emit('editMarker', { ...form.value });
			ElMessage.success(t('knowledgeAiReport.changesSaved'));
		} else {
			emit('addMarker', {
				id: Date.now(),
				label: (props.markerList.length + 1).toString(),
				name: form.value.name,
				description: form.value.description,
			});
			ElMessage.success(t('knowledgeAiReport.markerAdded'));
		}
		dialogVisible.value = false;
	});
}

function handleDelete(row: any) {
	ElMessageBox.confirm(t('knowledgeAiReport.deleteThisMarker'), t('knowledgeAiReport.message'), {
		confirmButtonText: t('knowledgeAiReport.confirm2'),
		cancelButtonText: t('knowledgeAiReport.cancel'),
		type: 'warning',
	})
		.then(() => {
			emit('removeMarker', row.id);
			ElMessage.success(t('knowledgeAiReport.deleted'));
		})
		.catch(() => {});
}
</script>
