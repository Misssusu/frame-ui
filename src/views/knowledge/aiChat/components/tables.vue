<template>
	<el-drawer :title="$t('aiChatUi.dataTable')" v-model="tableVisible" close-on-click-modal size="40%">
		<el-form :model="state.queryForm" @keyup.enter="getDataList" ref="queryRef">
			<el-row class="mb-2" :gutter="20">
				<el-col :span="12">
					<el-form-item :label="$t('aiChatUi.dataset')" prop="datasetName">
						<el-input :placeholder="$t('aiChatUi.enterDatasetName')" style="max-width: 200px" v-model="state.queryForm.datasetName" />
					</el-form-item>
				</el-col>

				<el-col :span="12">
					<el-form-item>
						<el-button @click="getDataList" icon="search" type="primary">
							{{ $t('common.queryBtn') }}
						</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ $t('common.resetBtn') }}</el-button>
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>

		<el-row class="mb-2"
			>{{ $t('aiChatUi.selectedDataset')
			}}<el-tag v-if="selectedDatasetName" class="ml-2" closable @close="clearSelection" :disable-transitions="false">
				{{ selectedDatasetName }}
			</el-tag>
		</el-row>
		<!-- Table Content -->
		<el-row>
			<el-table
				:data="state.dataList"
				style="width: 100%"
				v-loading="state.loading"
				border
				row-key="dataId"
				:current-row-key="selectedId"
				width="30%"
				@row-dblclick="handleRowDblClick"
				highlight-current-row
				:cell-style="tableStyle.cellStyle"
				:header-cell-style="tableStyle.headerCellStyle"
			>
				<el-table-column :label="t('table.index')" type="index" width="60" />
				<el-table-column :label="$t('aiChatUi.dataset')" prop="datasetName" show-overflow-tooltip />
				<el-table-column :label="$t('aiChatUi.description')" prop="description" show-overflow-tooltip />
			</el-table>
			<pagination @current-change="currentChangeHandle" @size-change="sizeChangeHandle" v-bind="state.pagination" />
		</el-row>
	</el-drawer>
</template>
<script setup lang="ts" name="AiTablesDialog">
import { i18n } from '/@/i18n';

import { fetchList, getObj } from '/@/api/knowledge/aiData';
import { BasicTableProps, useTable } from '/@/hooks/table';
import { useI18n } from 'vue-i18n';
import { useMessage } from '/@/hooks/message';

const props = defineProps<{ selectedId?: string }>();
const emit = defineEmits(['refresh', 'clear']);
const tableVisible = ref(false);
const { t } = useI18n();
const queryRef = ref();
const selectedDatasetName = ref<string | null>(null);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {
		datasetName: '',
	},
	pageList: fetchList,
	createdIsNeed: false,
});

const { getDataList, currentChangeHandle, sizeChangeHandle, tableStyle } = useTable(state);

const clearSelection = () => {
	selectedDatasetName.value = null;
	emit('clear');
};

const handleRowDblClick = (row: any) => {
	selectedDatasetName.value = row.datasetName;
	emit('refresh', row.dataId);
	useMessage().success(i18n.global.t('aiChatUi.selectedDataset2') + row.datasetName);
};

const resetQuery = () => {
	queryRef.value?.resetFields();
	getDataList();
};

let selectionRequest = 0;
const syncSelection = async () => {
	const request = ++selectionRequest;
	const id = props.selectedId;
	selectedDatasetName.value = null;
	if (!id) return;
	try {
		const { data } = await getObj(id);
		if (request === selectionRequest && props.selectedId === id) selectedDatasetName.value = data?.datasetName || id;
	} catch {
		if (request === selectionRequest && props.selectedId === id) selectedDatasetName.value = id;
	}
};
watch(() => props.selectedId, syncSelection);

const openDialog = () => {
	void syncSelection();
	getDataList();
	tableVisible.value = true;
};

defineExpose({
	openDialog,
});
</script>
