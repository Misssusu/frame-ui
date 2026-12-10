<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { Delete, Download, Loading } from '@element-plus/icons-vue';
import { saveAs } from 'file-saver';
import type { AiTenderVisual } from '/@/types/aiTender';
import { renderInfographicPng, renderInfographicSvg } from '/@/utils/infographic';

interface Props {
	visual: AiTenderVisual;
	disabled?: boolean;
}

interface Emits {
	rendered: [visualId: string, png: Blob];
	failed: [visualId: string];
	toggle: [visualId: string, enabled: boolean];
	delete: [visualId: string];
}

const props = withDefaults(defineProps<Props>(), { disabled: false });
const emit = defineEmits<Emits>();
const svg = shallowRef('');
const rendering = shallowRef(false);
const hidden = shallowRef(false);
const enabled = computed(() => props.visual.status === 'ENABLED');
const svgDataUrl = computed(() => (svg.value ? `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg.value)}` : ''));

watchImmediate(
	() => [props.visual.status, props.visual.syntax, props.visual.imageUrl] as const,
	() => void render()
);

async function render(): Promise<void> {
	if (rendering.value || hidden.value || !props.visual.syntax || props.visual.imageUrl) return;
	if (props.visual.status !== 'WAIT_RENDER') return;
	rendering.value = true;
	try {
		svg.value = await renderInfographicSvg(props.visual.syntax);
		const png = await renderInfographicPng(props.visual.syntax);
		emit('rendered', props.visual.id, png);
	} catch {
		hidden.value = true;
		emit('failed', props.visual.id);
	} finally {
		rendering.value = false;
	}
}

function download(): void {
	const url = props.visual.imageUrl;
	if (!url) return;
	saveAs(url, `${props.visual.title || t('aiTender.bidInfographic')}.png`);
}
</script>

<template>
	<article
		v-if="!hidden"
		class="mx-auto mt-5 w-full max-w-[920px] overflow-hidden rounded-xl border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]"
		:class="{ 'opacity-55': visual.status === 'DISABLED' }"
	>
		<header class="flex items-center justify-between gap-3 border-b border-[var(--el-border-color-extra-light)] px-4 py-2.5">
			<div class="min-w-0">
				<strong class="block truncate text-sm text-[var(--el-text-color-primary)]">{{ visual.title || t('aiTender.chapterInfographic') }}</strong>
				<span v-if="visual.reason" class="mt-0.5 block truncate text-[11px] text-[var(--el-text-color-secondary)]">{{ visual.reason }}</span>
			</div>
			<div v-if="visual.imageUrl" class="flex shrink-0 items-center gap-1">
				<el-switch
					:model-value="enabled"
					:disabled="disabled"
					size="small"
					inline-prompt
					:active-text="t('aiTender.with')"
					:inactive-text="t('aiTender.stop')"
					@update:model-value="emit('toggle', visual.id, Boolean($event))"
				/>
				<el-button :icon="Download" link :aria-label="t('aiTender.downloadInfographic')" @click="download" />
				<el-button
					:icon="Delete"
					link
					type="danger"
					:disabled="disabled"
					:aria-label="t('aiTender.deleteInfographic')"
					@click="emit('delete', visual.id)"
				/>
			</div>
		</header>
		<!-- A4/Word 导出画布固定为白底，深色主题下也保持与导出结果一致。 -->
		<div class="relative min-h-[220px] bg-white p-4 dark:bg-white">
			<img
				v-if="visual.imageUrl"
				:src="visual.imageUrl"
				:alt="visual.title || t('aiTender.chapterInfographic')"
				class="mx-auto block h-auto max-h-[520px] max-w-full"
			/>
			<img
				v-else-if="svgDataUrl"
				:src="svgDataUrl"
				:alt="visual.title || t('aiTender.chapterInfographicPreview')"
				class="mx-auto block h-auto max-h-[520px] max-w-full"
			/>
			<div v-else class="grid min-h-[220px] place-items-center text-[var(--el-text-color-secondary)]">
				<span class="inline-flex items-center gap-2 text-xs">
					<el-icon class="is-loading"><Loading /></el-icon>{{ t('aiTender.generatingInfographic') }}</span
				>
			</div>
		</div>
	</article>
</template>
