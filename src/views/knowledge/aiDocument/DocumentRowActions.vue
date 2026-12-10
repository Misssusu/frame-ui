<script setup lang="ts" name="DocumentRowActions">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed } from 'vue';
import { Delete, EditPen, MoreFilled, PriceTag, Refresh, Share, User, View } from '@element-plus/icons-vue';
import { auth } from '/@/utils/authFunction';

interface DocumentRow {
	id: string;
	sourceType?: string;
	sliceStatus?: string;
	graphStatus?: string;
	dataset?: {
		aiTagFlag?: string;
	};
}

type RowActionCommand = 'graph' | 'qa' | 'slice' | 'retry' | 'tag' | 'visibility' | 'delete';

const props = defineProps<{
	row: DocumentRow;
}>();

const emit = defineEmits<{
	'view-graph': [row: DocumentRow];
	'edit-qa': [row: DocumentRow];
	'view-document': [row: DocumentRow];
	retry: [row: DocumentRow];
	'view-slices': [row: DocumentRow];
	'edit-tags': [row: DocumentRow];
	'edit-visibility': [row: DocumentRow];
	'delete-row': [row: DocumentRow];
}>();

const isSliceFailed = computed(() => props.row.sliceStatus === '9');
const isManualQa = computed(() => props.row.sourceType === '5');
const canViewSlice = computed(() => auth('knowledge_aiSlice_view'));
const canEditSlice = computed(() => auth('knowledge_aiSlice_edit'));
const canEditDocument = computed(() => auth('knowledge_aiDocument_edit'));
const canDeleteDocument = computed(() => auth('knowledge_aiDocument_del'));
const hasSecondaryActions = computed(
	() =>
		props.row.graphStatus === '1' ||
		(isSliceFailed.value && isManualQa.value && canEditSlice.value) ||
		canViewSlice.value ||
		canDeleteDocument.value ||
		!isSliceFailed.value ||
		props.row.dataset?.aiTagFlag === '1' ||
		canEditDocument.value
);

const handleCommand = (command: RowActionCommand) => {
	const row = props.row;

	switch (command) {
		case 'graph':
			emit('view-graph', row);
			break;
		case 'qa':
			emit('edit-qa', row);
			break;
		case 'slice':
			emit('view-slices', row);
			break;
		case 'retry':
			emit('retry', row);
			break;
		case 'tag':
			emit('edit-tags', row);
			break;
		case 'visibility':
			emit('edit-visibility', row);
			break;
		case 'delete':
			emit('delete-row', row);
			break;
	}
};
</script>

<template>
	<div class="flex items-center justify-center gap-1 whitespace-nowrap" @dblclick.stop>
		<el-button v-if="isSliceFailed" :icon="Refresh" text type="primary" @click.stop="emit('retry', row)">
			{{ t('knowledgeAiDocument.retry') }}
		</el-button>
		<template v-else-if="isManualQa">
			<el-button v-if="canEditSlice" :icon="EditPen" text type="primary" @click.stop="emit('edit-qa', row)">
				{{ t('knowledgeAiDocument.qA') }}
			</el-button>
		</template>
		<el-button v-else :icon="View" text type="primary" :disabled="row.sliceStatus !== '1'" @click.stop="emit('view-document', row)">
			{{ t('knowledgeAiDocument.document') }}
		</el-button>

		<el-dropdown v-if="hasSecondaryActions" trigger="click" @command="handleCommand">
			<el-button :icon="MoreFilled" text type="primary" :aria-label="t('knowledgeAiDocument.moreActions')" @click.stop>
				{{ t('knowledgeAiDocument.more') }}
			</el-button>
			<template #dropdown>
				<el-dropdown-menu>
					<el-dropdown-item v-if="row.graphStatus === '1'" :icon="Share" command="graph" :disabled="row.sliceStatus !== '1'">
						{{ t('knowledgeAiDocument.graph') }}
					</el-dropdown-item>
					<el-dropdown-item v-if="isSliceFailed && isManualQa && canEditSlice" :icon="EditPen" command="qa">
						{{ t('knowledgeAiDocument.qA') }}
					</el-dropdown-item>
					<el-dropdown-item v-if="canViewSlice" :icon="EditPen" command="slice"> {{ t('knowledgeAiDocument.chunks') }} </el-dropdown-item>
					<el-dropdown-item v-if="!isSliceFailed" :icon="Refresh" command="retry"> {{ t('knowledgeAiDocument.retry') }} </el-dropdown-item>
					<el-dropdown-item v-if="row.dataset?.aiTagFlag === '1'" :icon="PriceTag" command="tag">
						{{ t('knowledgeAiDocument.tags') }}
					</el-dropdown-item>
					<el-dropdown-item v-if="canEditDocument" :icon="User" command="visibility"> {{ t('knowledgeAiDocument.visibility') }} </el-dropdown-item>
					<el-dropdown-item v-if="canDeleteDocument" :icon="Delete" command="delete" divided>
						{{ t('knowledgeAiDocument.delete') }}
					</el-dropdown-item>
				</el-dropdown-menu>
			</template>
		</el-dropdown>
	</div>
</template>
