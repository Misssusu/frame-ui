<template>
	<div class="flex flex-col chat-content-container">
		<div ref="scrollContainerRef" class="flex-grow overflow-auto scroll-container">
			<div ref="messageContentRef" class="flex-1 mx-4 mb-4">
				<div class="flex flex-col py-4 rounded-lg group">
					<chat-welcome :prologue-list="prologueList" @quick-problem="(val: string) => emit('quickProblem', val)" />

					<chat-message
						v-for="(item, index) in filteredMessageList"
						:key="index"
						:message="item"
						:index="index"
						:message-list="messageList"
						:is-finish="isFinish"
						:role-alias="roleAlias"
						:collapse-states="collapseStates"
						:report-data-id="reportDataId"
						:report-selected="selectedReportRecordIds.includes(normalizeReportRecordId(item.messageKey))"
						:rag-trace-state="ragTraceStates[String(item.messageKey || '')]"
						@copy-text="(content: string) => emit('copyText', content)"
						@quick-problem="(val: string) => emit('quickProblem', val)"
						@regenerate="emit('regenerate')"
						@stop-generate="emit('stopGenerate')"
						@add-message="(message) => emit('addMessage', message)"
						@toggle-report-selection="(payload) => emit('toggleReportSelection', payload)"
						@open-rag-trace="emit('openRagTrace', String(item.messageKey || ''))"
						ref="chatMessageRef"
					/>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { useResizeObserver, useScroll } from '@vueuse/core';
import ChatWelcome from './chat-welcome.vue';
import ChatMessage from './chat-message.vue';
import type { ChatMessage as MessageType, PrologueItem } from '/@/types/knowledge/chat';
import type { RagTraceState } from '../ts/ragTrace';
import { normalizeReportRecordId } from '../ts/reportSelection';

const props = defineProps({
	messageList: {
		type: Array as () => MessageType[],
		required: true,
	},
	prologueList: {
		type: Array as () => PrologueItem[],
		required: true,
	},
	isFinish: {
		type: Boolean,
		default: true,
	},
	roleAlias: {
		type: Object,
		required: true,
	},
	collapseStates: {
		type: Object,
		required: true,
	},
	reportDataId: {
		type: String,
		default: '',
	},
	selectedReportRecordIds: {
		type: Array as () => string[],
		default: () => [],
	},
	ragTraceStates: {
		type: Object as () => Record<string, RagTraceState>,
		default: () => ({}),
	},
});

const emit = defineEmits([
	'quickProblem',
	'copyText',
	'regenerate',
	'stopGenerate',
	'scrollToBottom',
	'addMessage',
	'toggleReportSelection',
	'openRagTrace',
]);

const scrollContainerRef = ref<HTMLElement | null>(null);
const messageContentRef = ref<HTMLElement | null>(null);
let followBottom = true;
const { arrivedState, directions, y } = useScroll(scrollContainerRef, {
	offset: { bottom: 32 },
	onScroll: () => {
		if (arrivedState.bottom) {
			followBottom = true;
		} else if (directions.top) {
			// 用户向上翻阅时暂停跟随，回到底部后恢复。
			followBottom = false;
		}
	},
});

const filteredMessageList = computed(() => {
	return props.messageList.filter((item) => item != null);
});

const scrollToBottom = (force = true) => {
	if (force) followBottom = true;
	nextTick(() => {
		if (!scrollContainerRef.value || !followBottom) return;
		y.value = scrollContainerRef.value.scrollHeight;
	});
};

// 表格、图表及推荐问题会在消息到达后继续渲染，不能只依赖消息条数或 SSE 状态。
useResizeObserver([messageContentRef, scrollContainerRef], () => scrollToBottom(false));

onMounted(() => {
	scrollToBottom();
});

watch([() => props.messageList, () => props.messageList.length], () => scrollToBottom(), { flush: 'post' });

defineExpose({
	scrollToBottom,
});
</script>

<style scoped>
.flex-grow {
	flex-grow: 1;
}

.chat-content-container {
	/* 调整高度以利用移除header后的空间 - 从 120px 减少到 60px */
	height: calc(100vh - 60px);
	overflow: hidden;
}

.scroll-container {
	height: 100%;
	overflow-y: auto;
	scrollbar-width: thin;
	scrollbar-color: rgba(155, 155, 155, 0.4) transparent;
}

/* Light mode scrollbar */
.scroll-container::-webkit-scrollbar {
	width: 8px;
}

.scroll-container::-webkit-scrollbar-track {
	background: transparent;
	margin: 8px 0;
}

.scroll-container::-webkit-scrollbar-thumb {
	background-color: rgba(155, 155, 155, 0.3);
	border-radius: 4px;
	transition: background-color 0.2s ease, box-shadow 0.2s ease;
}

.scroll-container::-webkit-scrollbar-thumb:hover {
	background-color: rgba(155, 155, 155, 0.5);
	box-shadow: 0 0 6px rgba(155, 155, 155, 0.3);
}

/* Dark mode scrollbar */
[data-theme='dark'] .scroll-container {
	scrollbar-color: rgba(56, 68, 77, 0.6) transparent;
}

[data-theme='dark'] .scroll-container::-webkit-scrollbar-thumb {
	background-color: rgba(56, 68, 77, 0.5);
}

[data-theme='dark'] .scroll-container::-webkit-scrollbar-thumb:hover {
	background-color: rgba(56, 68, 77, 0.7);
	box-shadow: 0 0 6px rgba(29, 155, 240, 0.2);
}
</style>
