<template>
	<button
		type="button"
		class="btn btn-ghost btn-xs btn-circle tooltip"
		:data-tip="$t('aiChatUi.trace')"
		:aria-label="$t('aiChatUi.viewTheRAGExecutionTraceForThisAnswer')"
		@click="emit('open')"
	>
		<el-icon class="text-base" aria-hidden="true">
			<Connection />
		</el-icon>
	</button>
</template>

<script setup lang="ts">
import { Connection } from '@element-plus/icons-vue';

const emit = defineEmits<{
	(e: 'open'): void;
}>();
</script>
