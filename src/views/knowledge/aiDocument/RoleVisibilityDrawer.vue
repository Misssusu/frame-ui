<script setup lang="ts" name="RoleVisibilityDrawer">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { watchImmediate } from '@vueuse/core';
import { computed, shallowRef } from 'vue';
import OrgSelector from '/@/components/OrgSelector/index.vue';
import type { OrgItem } from '/@/components/OrgSelector/types';
import { getDocumentVisibility, updateDocumentVisibility } from '/@/api/knowledge/aiDocument';
import { useMessage } from '/@/hooks/message';

import type { DocumentVisibilityMode } from './roleVisibility';

interface Props {
	documentId: string | number;
}

interface RequestError {
	msg?: string;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	saved: [];
}>();

const visible = defineModel<boolean>({ required: true });

const loading = shallowRef(false);
const saving = shallowRef(false);
const dataReady = shallowRef(false);
const loadSeq = shallowRef(0);
const visibilityMode = shallowRef<DocumentVisibilityMode>('unrestricted');
const selectedItems = shallowRef<OrgItem[]>([]);

const canSave = computed(
	() => dataReady.value && !loading.value && !saving.value && (visibilityMode.value === 'unrestricted' || selectedItems.value.length > 0)
);

const getErrorMessage = (error: unknown, fallback: string): string => {
	if (typeof error === 'object' && error !== null && 'msg' in error) {
		const { msg } = error as RequestError;
		if (msg) return msg;
	}
	return fallback;
};

const isCurrentLoad = (seq: number, documentId: string) => seq === loadSeq.value && visible.value && String(props.documentId) === documentId;

const resetState = () => {
	loadSeq.value += 1;
	loading.value = false;
	dataReady.value = false;
	visibilityMode.value = 'unrestricted';
	selectedItems.value = [];
};

const loadVisibility = async () => {
	const seq = ++loadSeq.value;
	const documentId = String(props.documentId);
	loading.value = true;
	dataReady.value = false;

	try {
		const documentResponse = await getDocumentVisibility(documentId);
		if (!isCurrentLoad(seq, documentId)) return;
		selectedItems.value =
			documentResponse.data.visibleUsers ??
			(documentResponse.data.roleIds ?? []).map((id) => ({
				id,
				type: 'role',
				name: `角色 ${id}`,
			}));
		visibilityMode.value = selectedItems.value.length > 0 ? 'restricted' : 'unrestricted';
		dataReady.value = true;
	} catch (error: unknown) {
		if (!isCurrentLoad(seq, documentId)) return;
		dataReady.value = false;
		useMessage().error(getErrorMessage(error, t('knowledgeAiDocument.cannotLoadDocumentVisibility')));
	} finally {
		if (seq === loadSeq.value) {
			loading.value = false;
		}
	}
};

watchImmediate(
	() => [visible.value, props.documentId] as const,
	([isVisible, documentId]) => {
		if (isVisible && String(documentId).trim()) {
			resetState();
			void loadVisibility();
		}
	}
);

const closeDrawer = () => {
	visible.value = false;
};

const saveVisibility = async () => {
	if (!canSave.value) return;

	saving.value = true;
	try {
		await updateDocumentVisibility({
			id: props.documentId,
			visibleUsers: visibilityMode.value === 'restricted' ? selectedItems.value : [],
		});
		useMessage().success(t('knowledgeAiDocument.visibilitySaved'));
		emit('saved');
		closeDrawer();
	} catch (error: unknown) {
		useMessage().error(getErrorMessage(error, t('knowledgeAiDocument.cannotSaveVisibility')));
	} finally {
		saving.value = false;
	}
};
</script>

<template>
	<el-drawer
		v-model="visible"
		:title="t('knowledgeAiDocument.documentRetrievalVisibility')"
		size="min(560px, 100%)"
		destroy-on-close
		:close-on-click-modal="!saving"
		:close-on-press-escape="!saving"
		@closed="resetState"
	>
		<div v-loading="loading" class="min-h-80">
			<el-radio-group v-model="visibilityMode" :disabled="loading || saving || !dataReady">
				<el-radio value="unrestricted">不限制</el-radio>
				<el-radio value="restricted">指定范围</el-radio>
			</el-radio-group>
			<p>需先有知识库访问权限；以下部门、岗位、人员、角色满足任意一项即可检索此文档。部门不含子部门。</p>
			<OrgSelector v-if="visibilityMode === 'restricted'" v-model="selectedItems" :multiple="true" :disabled="loading || saving || !dataReady" />
		</div>

		<template #footer>
			<el-button :disabled="saving" @click="closeDrawer"> {{ t('knowledgeAiDocument.cancel') }} </el-button>
			<el-button type="primary" :loading="saving" :disabled="!canSave" @click="saveVisibility"> {{ t('knowledgeAiDocument.save') }} </el-button>
		</template>
	</el-drawer>
</template>

<style scoped>
/* el-drawer 壳：header/title 非 content slot，无法用 Tailwind 原子类覆盖 */
:deep(.el-drawer__header) {
	margin-bottom: 16px;
}

:deep(.el-drawer__title) {
	font-size: 18px;
	font-weight: 600;
}
</style>
