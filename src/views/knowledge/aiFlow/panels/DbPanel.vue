<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 数据源选择 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.dataSource') }} </span>
			</div>
			<el-select v-model="node.dbParams.dbId" class="w-full" :placeholder="$t('aiFlowMessages.selectADataSource')" @change="handleDbChange">
				<el-option value="" :label="$t('aiFlowMessages.selectADataSource')" />
				<el-option v-for="db in dbList" :key="db.id" :value="db.name" :label="db.name" />
			</el-select>
		</div>

		<!-- SQL语句 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.sqlStatement') }} </span>
			</div>
			<code-editor v-model="node.dbParams.sql" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="250px" />
		</div>

		<!-- 输出变量 -->
		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>
			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-text> {{ $t('aiFlowMessages.variableName') }} </el-text>
								<el-tag>{{ output.name }}</el-tag>
							</el-col>
							<el-col :span="2">
								<el-text>|</el-text>
							</el-col>
							<el-col :span="11">
								<el-text> {{ $t('aiFlowMessages.variableType') }} </el-text>
								<el-tag>{{ output.type }}</el-tag>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import InputParamsEditor from './components/InputParamsEditor.vue';
defineOptions({ name: 'DbPanel' });

import { nextTick, onMounted, ref, toRef } from 'vue';
import { getDatasourceList } from '/@/api/knowledge/aiDatasource';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'db'> }>();

if (!props.node.dbParams) {
	props.node.dbParams = {
		sql: '',
		dbId: '',
		dbName: '',
	};
}

const dbList = ref<any[]>([]);
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

async function loadDbList() {
	const { data } = await getDatasourceList();
	dbList.value = data || [];
}

function handleDbChange() {
	if (!props.node.dbParams.dbId) {
		props.node.dbParams.dbName = '';
		updateValidationStatus();
		return;
	}
	const selectedDb = dbList.value.find((db) => db.name === props.node.dbParams.dbId);
	if (selectedDb) {
		props.node.dbParams.dbName = selectedDb.name;
	}
	updateValidationStatus();
}

onMounted(async () => {
	await loadDbList();
	handleDbChange();
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
