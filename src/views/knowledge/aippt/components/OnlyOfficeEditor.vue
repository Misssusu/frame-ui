<script setup lang="ts">
import { onMounted, watch } from 'vue';
import { useOnlyOfficeEditor } from '../composables/useOnlyOfficeEditor';

const props = defineProps<{ documentServerUrl: string; config: Record<string, unknown> }>();
const emit = defineEmits<{ ready: []; error: [error: unknown] }>();
const elementId = `onlyoffice-editor-${Math.random().toString(36).slice(2)}`;
const { mount } = useOnlyOfficeEditor();

async function start(): Promise<void> {
	try {
		if (await mount(elementId, props.documentServerUrl, props.config)) emit('ready');
	} catch (error) {
		emit('error', error);
	}
}

onMounted(start);
watch(() => [props.documentServerUrl, props.config] as const, start);
</script>

<template><div :id="elementId" class="h-full min-h-[620px] w-full bg-[var(--el-bg-color)]" /></template>
