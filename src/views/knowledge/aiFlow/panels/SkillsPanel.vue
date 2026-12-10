<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- Skills 配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.skillsConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2">Skills：</span>
						<el-select
							v-model="selectedSkillIds"
							multiple
							collapse-tags
							collapse-tags-tooltip
							:placeholder="$t('aiFlowMessages.selectSkillsMultipleAllowed')"
							class="flex-1"
							@change="onSkillChange"
						>
							<el-option v-for="skill in skillList" :key="skill.skillId" :label="skill.name" :value="String(skill.skillId)">
								<span style="float: left">{{ skill.name }}</span>
								<span style="float: right; color: #8492a6; font-size: 13px">{{ skill.version }}</span>
							</el-option>
						</el-select>
					</div>
				</div>
				<div v-if="node.skillsParams.skillId" class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.promptLabel') }} </span>
						<code-editor
							v-model="node.skillsParams.prompt"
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
defineOptions({ name: 'SkillsPanel' });

import { ref, toRef, onMounted, nextTick, computed, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import { list } from '/@/api/knowledge/aiSkills';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import CodeEditor from '../components/CodeEditor.vue';
import InputParamsEditor from './components/InputParamsEditor.vue';

const props = defineProps<{ node: NodeOfType<'skills'> }>();
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, addOutput, removeOutput, validate, updateValidationStatus } =
	useNodePanel(toRef(props, 'node'));

const skillList = ref<any[]>([]);
const selectedSkillIds = computed<string[]>({
	get: () => {
		const raw = props.node.skillsParams?.skillId;
		return raw ? String(raw).split(',').filter(Boolean) : [];
	},
	set: (ids) => {
		props.node.skillsParams.skillId = ids.join(',');
	},
});

async function fetchSkillList() {
	try {
		const { data } = await list();
		skillList.value = (data || []).filter((s: any) => s.skillEnabled === '1');
	} catch {
		skillList.value = [];
	}
}

function onSkillChange(ids: string[]) {
	const names = ids.map((id) => skillList.value.find((s: any) => String(s.skillId) === id)?.name).filter(Boolean);
	props.node.skillsParams.skillName = names.join(',');
}

watch(inputParams, () => updateValidationStatus(), { deep: true });

onMounted(async () => {
	if (!props.node.skillsParams) {
		props.node.skillsParams = { skillId: '', skillName: '', prompt: '' };
	}
	await fetchSkillList();
	if (!outputParams.value.length) {
		outputParams.value.push({ name: 'result', type: 'string' });
	}
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
