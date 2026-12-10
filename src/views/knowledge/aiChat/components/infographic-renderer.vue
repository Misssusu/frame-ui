<template>
	<div class="infographic-wrapper">
		<!-- 信息图容器 -->
		<div class="infographic-container relative w-full min-h-[400px] max-h-[800px] overflow-auto rounded-lg bg-base-100 p-4">
			<div ref="containerRef" class="h-[400px] w-full" :class="{ invisible: errorMessage && !streaming }"></div>
			<div v-if="errorMessage && !streaming" class="absolute inset-4 overflow-auto">
				<p class="text-sm text-error" role="status">{{ errorMessage }}</p>
				<div class="mt-3 whitespace-pre-wrap break-words">{{ syntax }}</div>
			</div>
		</div>

		<!-- 操作按钮 -->
		<div v-if="showActions" class="flex items-center justify-end gap-2 mt-4">
			<button @click="handleEdit" class="gap-2 btn btn-sm btn-outline">
				<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path
						stroke-linecap="round"
						stroke-linejoin="round"
						stroke-width="2"
						d="M11 5H6a2 2 0 00-2 2v11a2 2 0 002 2h11a2 2 0 002-2v-5m-1.414-9.414a2 2 0 112.828 2.828L11.828 15H9v-2.828l8.586-8.586z"
					/></svg
				>{{ $t('aiChatUi.edit') }}
			</button>

			<button @click="handleCopy" class="gap-2 btn btn-sm btn-outline">
				<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path
						stroke-linecap="round"
						stroke-linejoin="round"
						stroke-width="2"
						d="M8 16H6a2 2 0 01-2-2V6a2 2 0 012-2h8a2 2 0 012 2v2m-6 12h8a2 2 0 002-2v-8a2 2 0 00-2-2h-8a2 2 0 00-2 2v8a2 2 0 002 2z"
					/></svg
				>{{ $t('aiChatUi.copy') }}
			</button>

			<div class="dropdown dropdown-end">
				<label tabindex="0" class="gap-2 btn btn-sm btn-outline">
					<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path
							stroke-linecap="round"
							stroke-linejoin="round"
							stroke-width="2"
							d="M4 16v1a3 3 0 003 3h10a3 3 0 003-3v-1m-4-4l-4 4m0 0l-4-4m4 4V4"
						/></svg
					>{{ $t('aiChatUi.export') }}</label
				>
				<ul tabindex="0" class="dropdown-content z-[1] menu p-2 shadow bg-base-100 rounded-box w-32">
					<li>
						<a @click="handleExport('png')">{{ $t('aiChatUi.exportPNG') }}</a>
					</li>
					<li>
						<a @click="handleExport('svg')">{{ $t('aiChatUi.exportSVG') }}</a>
					</li>
				</ul>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { Infographic } from '@antv/infographic';
import { useClipboard } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';
import { toPng } from 'html-to-image';

const props = withDefaults(
	defineProps<{
		syntax: string;
		showActions?: boolean;
		streaming?: boolean;
	}>(),
	{ showActions: true }
);

const emit = defineEmits<{
	edit: [];
}>();

const containerRef = ref<HTMLDivElement>();
const errorMessage = ref('');
let infographic: Infographic | null = null;

const isDark = computed(() => document.documentElement.getAttribute('data-theme') === 'dark');

const renderInfographic = (syntax: string) => {
	if (!syntax || !containerRef.value) return;

	try {
		errorMessage.value = '';
		infographic?.destroy();

		infographic = new Infographic({
			container: containerRef.value,
			width: '100%',
			height: '100%',
		});

		infographic.on('error', () => {
			errorMessage.value = i18n.global.t('aiChatUi.cannotRenderCheckTheSyntax');
		});
		infographic.render(syntax);
	} catch (error: any) {
		errorMessage.value = error.message || i18n.global.t('aiChatUi.cannotRenderCheckTheSyntax');
		console.error('Infographic render error:', error);
	}
};

const downloadFile = (href: string, filename: string) => {
	const link = document.createElement('a');
	link.download = filename;
	link.href = href;
	link.click();
};

const handleEdit = () => emit('edit');

const { copy } = useClipboard({ legacy: true });

const handleCopy = async () => {
	try {
		await copy(props.syntax);
		useMessage().success(i18n.global.t('aiChatUi.syntaxCopiedToClipboard'));
	} catch {
		useMessage().error(i18n.global.t('aiChatUi.cannotCopy'));
	}
};

const handleExport = async (format: 'png' | 'svg') => {
	if (!containerRef.value) return;

	try {
		if (format === 'png') {
			const dataUrl = await toPng(containerRef.value, {
				pixelRatio: 2,
				backgroundColor: isDark.value ? '#1f2937' : '#ffffff',
				skipFonts: true,
			});
			downloadFile(dataUrl, `infographic-${Date.now()}.png`);
			useMessage().success(i18n.global.t('aiChatUi.pngExported'));
		} else {
			const svgElement = containerRef.value.querySelector('svg');
			if (!svgElement) {
				useMessage().error(i18n.global.t('aiChatUi.cannotFindTheSVGElement'));
				return;
			}
			const svgData = new XMLSerializer().serializeToString(svgElement);
			const blob = new Blob([svgData], { type: 'image/svg+xml;charset=utf-8' });
			const url = URL.createObjectURL(blob);
			downloadFile(url, `infographic-${Date.now()}.svg`);
			URL.revokeObjectURL(url);
			useMessage().success(i18n.global.t('aiChatUi.svgExported'));
		}
	} catch (error) {
		useMessage().error(i18n.global.t('aiChatUi.cannotExport'));
		console.error('Export error:', error);
	}
};

watch(
	() => props.syntax,
	(newSyntax) => {
		if (newSyntax && containerRef.value) {
			renderInfographic(newSyntax);
		}
	}
);

watch(isDark, () => {
	if (infographic) {
		renderInfographic(props.syntax);
	}
});

onMounted(() => {
	if (props.syntax) {
		renderInfographic(props.syntax);
	}
});

onBeforeUnmount(() => {
	infographic?.destroy();
});
</script>

<style scoped>
.infographic-container {
	transition: all 0.3s ease;
}

[data-theme='dark'] .infographic-container {
	@apply border-base-content/10 bg-base-200;
}
</style>
