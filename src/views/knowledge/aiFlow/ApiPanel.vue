<template>
	<el-dialog
		class="ai-flow-scope"
		:model-value="modelValue"
		@update:model-value="(val: boolean) => emit('update:modelValue', val)"
		:title="$t('aiFlowMessages.apiInformation')"
		width="800px"
		:close-on-click-modal="false"
		:close-on-press-escape="false"
		destroy-on-close
		append-to-body
	>
		<div class="bg-white rounded-lg shadow-md">
			<div class="mb-4">
				<div class="mt-4">
					<el-tabs v-model="activeTab">
						<el-tab-pane :label="$t('aiFlowMessages.streamingSse')" name="sse">
							<code-editor
								:model-value="sseCurlCommand"
								mode="shell"
								:read-only="true"
								:height="320"
								theme="darcula"
								:options="{ lineNumbers: false, showCopy: true }"
							/>
						</el-tab-pane>
						<el-tab-pane label="Blocking (JSON)" name="blocking">
							<code-editor
								:model-value="blockingCurlCommand"
								mode="shell"
								:read-only="true"
								:height="320"
								theme="darcula"
								:options="{ lineNumbers: false, showCopy: true }"
							/>
						</el-tab-pane>
					</el-tabs>
				</div>
			</div>
		</div>
	</el-dialog>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { computed, inject, ref } from 'vue';
import type { PropType } from 'vue';
import type { ParamItem } from './types/node';
import { buildApiParamsObject } from './utils/apiPanelParams';
import CodeEditor from '/@/components/CodeEditor/index.vue';
import { Session } from '/@/utils/storage';
import { flowDesignerContextKey } from './types/designer';

const props = defineProps({
	modelValue: {
		type: Boolean,
		required: true,
	},
	flowId: {
		type: String,
		required: true,
	},
	startParams: {
		type: Array as PropType<ParamItem[]>,
		default: () => [],
	},
	publicPassword: {
		type: String as PropType<string | null | undefined>,
		default: '',
	},
});

const emit = defineEmits(['update:modelValue']);

const parent = inject(flowDesignerContextKey, null);

// Tab 切换状态
const activeTab = ref<'sse' | 'blocking'>('sse');

const isMicro = import.meta.env.VITE_IS_MICRO === 'true' ? true : false;
const streamApiUrl = computed(() => `${window.location.origin}/api/${isMicro ? 'knowledge' : 'admin'}/aiFlow/execute/stream`);
const blockingApiUrl = computed(() => `${window.location.origin}/api/${isMicro ? 'knowledge' : 'admin'}/aiFlow/execute`);

// 生成 conversationId
const conversationId = computed(() => Date.now().toString());

// 根据 startParams 生成 params 对象
const paramsObject = computed(() => {
	return buildApiParamsObject(parent?.nodes, props.startParams);
});

const hasAccessKey = computed(() => {
	return Boolean(props.publicPassword?.trim());
});

const requestBody = computed(() => {
	const requestBody: Record<string, unknown> = {
		id: props.flowId,
		conversationId: conversationId.value,
	};

	if (hasAccessKey.value) {
		requestBody.accessKey = i18n.global.t('aiFlowMessages.yourAccessKey');
	}

	Object.assign(requestBody, {
		params: paramsObject.value,
		envs: {},
	});

	return requestBody;
});

function formatBody(body: Record<string, unknown>) {
	return JSON.stringify(body, null, 2)
		.split('\n')
		.map((line, index) => (index === 0 ? line : '       ' + line))
		.join('\n')
		.replace(/'/g, "\\'");
}

const sseCurlCommand = computed((): string => {
	return `curl -X POST '${streamApiUrl.value}' \\
     --header 'Authorization: Bearer ${Session.getToken()}' \\
     --header 'TENANT-ID: ${Session.getTenant()}' \\
     --header 'Accept: text/event-stream' \\
     --header 'Content-Type: application/json' \\
     --data-raw '${formatBody(requestBody.value)}'`;
});

const blockingCurlCommand = computed((): string => {
	return `curl -X POST '${blockingApiUrl.value}' \\
     --header 'Authorization: Bearer ${Session.getToken()}' \\
     --header 'TENANT-ID: ${Session.getTenant()}' \\
     --header 'Content-Type: application/json' \\
     --data-raw '${formatBody(requestBody.value)}'

# ${i18n.global.t('aiFlowMessages.responseExample')}
# {
#   "result": {
#     "content": "...",
#     "...": "${i18n.global.t('aiFlowMessages.endOutputFields')}"
#   },
#   "nodes": [],
#   "totalTokens": 0,
#   "duration": 0
# }`;
});
</script>

<style lang="scss" scoped>
.api-info {
	code {
		font-family: Monaco, monospace;
		font-size: 0.9em;
	}
}
</style>
