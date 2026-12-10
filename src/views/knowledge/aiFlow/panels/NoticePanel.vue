<template>
	<div class="panel-content">
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 消息模板 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.messageTemplate') }} </span>
			</div>

			<div class="mb-2 template-select">
				<el-select
					v-model="node.noticeParams.channelId"
					:placeholder="$t('aiFlowMessages.selectAChannel')"
					style="width: 200px"
					@change="handleChannelChange"
				>
					<el-option v-for="channel in channelList" :key="channel.value" :value="channel.value" :label="channel.label" />
				</el-select>
				<el-select
					v-model="node.noticeParams.templateId"
					:placeholder="$t('aiFlowMessages.selectATemplate')"
					style="width: 400px"
					:disabled="!node.noticeParams.channelId"
					@change="handleTemplateChange"
				>
					<el-option v-for="template in templateList" :key="template.configKey" :value="template.configKey" :label="template.configName" />
				</el-select>
			</div>
		</div>

		<!-- 消息内容 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.messageContent') }} </span>
			</div>
			<code-editor v-model="node.noticeParams.templateCode" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="250px" />
		</div>
	</div>
</template>

<script setup lang="ts">
import InputParamsEditor from './components/InputParamsEditor.vue';
import { i18n } from '/@/i18n';
defineOptions({ name: 'NoticePanel' });

import { computed, nextTick, onMounted, ref, toRef, watch } from 'vue';
import { list } from '/@/api/admin/message';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'notice'> }>();

if (!props.node.noticeParams) {
	props.node.noticeParams = {
		message: '',
		channelId: '',
		templateId: '',
		templateCode: '',
	};
}

const channelList = [
	{
		value: 'webhook',
		label: 'HOOK',
	},
	{
		value: 'sms',
		get label() {
			return i18n.global.t('aiFlowMessages.sms');
		},
	},
	{
		value: 'email',
		get label() {
			return i18n.global.t('aiFlowMessages.email');
		},
	},
];

const templateList = ref<any[]>([]);
const { inputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));
const currentTemplate = computed(() => templateList.value.find((template) => template.configKey === props.node.noticeParams.templateId) || null);

async function handleChannelChange() {
	if (!props.node.noticeParams.channelId) {
		templateList.value = [];
		props.node.noticeParams.templateId = '';
		props.node.noticeParams.templateCode = '';
		updateValidationStatus();
		return;
	}
	const { data } = await list({ messageType: props.node.noticeParams.channelId });
	templateList.value = data || [];
	if (!templateList.value.some((template) => template.configKey === props.node.noticeParams.templateId)) {
		props.node.noticeParams.templateId = '';
		props.node.noticeParams.templateCode = '';
	}
	updateValidationStatus();
}

function handleTemplateChange() {
	if (currentTemplate.value) {
		props.node.noticeParams.templateId = currentTemplate.value.configKey;
		props.node.noticeParams.templateCode = currentTemplate.value.templateCode;
	} else {
		props.node.noticeParams.templateCode = '';
	}
	updateValidationStatus();
}

watch(
	() => props.node.noticeParams?.templateCode,
	() => updateValidationStatus()
);

onMounted(async () => {
	if (props.node.noticeParams.channelId) {
		await handleChannelChange();
	}
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.template-select {
	display: flex;
	gap: 10px;
}

.template-select .form-select {
	flex: 1;
}

.template-params {
	margin-bottom: 8px;
	padding: 8px;
	background-color: #f5f7fa;
	border-radius: 4px;
}

.template-param-title {
	font-size: 12px;
	color: #606266;
	margin-bottom: 4px;
}

.template-param-content {
	font-size: 14px;
	color: #303133;
	word-break: break-all;
}
</style>
