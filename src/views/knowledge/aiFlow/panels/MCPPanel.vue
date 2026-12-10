<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- MCP 配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.mcpConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.mcpService') }} </span>
						<el-select
							v-model="mcpIds"
							:placeholder="$t('aiFlowMessages.selectAnMcpService')"
							class="flex-1"
							multiple
							filterable
							collapse-tags
							collapse-tags-tooltip
						>
							<el-option v-for="mcp in mcpList" :key="mcp.mcpId" :label="mcp.name" :value="String(mcp.mcpId)">
								<span style="float: left">{{ mcp.name }}</span>
								<span style="float: right; color: #8492a6; font-size: 13px">{{ mcp.mcpType }}</span>
							</el-option>
						</el-select>
					</div>
				</div>
				<div class="mb-2 param-item" v-if="node.mcpParams.mcpId">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.requestPrompt') }} </span>
						<code-editor
							v-model="node.mcpParams.prompt"
							:variables="inputParams"
							:json="false"
							:readonly="false"
							theme="nord"
							height="80px"
							class="flex-1"
						/>
					</div>
				</div>
			</el-form>
		</div>

		<!-- 输出变量部分 -->
		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
				<el-button type="primary" size="small" @click="addOutput">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="output.name" :placeholder="$t('aiFlowMessages.variableNameDescription')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="output.type" :placeholder="$t('aiFlowMessages.variableTypeDescription')" class="w-full">
									<el-option :label="$t('aiFlowMessages.text')" value="string" />
									<el-option :label="$t('aiFlowMessages.number')" value="number" />
									<el-option :label="$t('aiFlowMessages.boolean')" value="boolean" />
									<el-option :label="$t('aiFlowMessages.object')" value="object" />
									<el-option :label="$t('aiFlowMessages.array')" value="array" />
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeOutput(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'McpPanel' });

import { ref, computed, toRef, onMounted, nextTick } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import { list } from '/@/api/knowledge/aiMcpConfig';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import CodeEditor from '../components/CodeEditor.vue';
import InputParamsEditor from './components/InputParamsEditor.vue';

const props = defineProps<{ node: NodeOfType<'mcp'> }>();
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, addOutput, removeOutput, validate, updateValidationStatus } =
	useNodePanel(toRef(props, 'node'));

const mcpList = ref<any[]>([]);
// 多选以逗号串存入 mcpId，兼容旧流程的单个 ID
const mcpIds = computed({
	get: () =>
		String(props.node.mcpParams?.mcpId ?? '')
			.split(',')
			.filter(Boolean),
	set: (ids: string[]) => {
		props.node.mcpParams.mcpId = ids.join(',');
		props.node.mcpParams.mcpName = mcpList.value
			.filter((mcp: any) => ids.includes(String(mcp.mcpId)))
			.map((mcp: any) => mcp.name)
			.join(',');
	},
});

async function fetchMcpList() {
	try {
		const { data } = await list();
		mcpList.value = data || [];
	} catch {
		mcpList.value = [];
	}
}

onMounted(async () => {
	if (!props.node.mcpParams) {
		props.node.mcpParams = { mcpId: '', mcpName: '', prompt: '' };
	}
	await fetchMcpList();
	if (!outputParams.value.length) {
		outputParams.value.push({ name: 'content', type: 'String' });
	}
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
