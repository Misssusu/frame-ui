<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { Refresh, View } from '@element-plus/icons-vue';
import type { AipptSlide, AipptVisualKind } from '/@/types/aippt';
import {
	AIPPT_NON_TEXT_VISUAL_OPTIONS,
	buildAipptInfographicSyntax,
	renderAipptInfographicSvg,
	withoutAipptInfographicTitle,
	type AipptVisualTheme,
} from '../core/visualPlan';

const props = defineProps<{
	slide: AipptSlide;
	theme: AipptVisualTheme;
	busy: boolean;
}>();

const emit = defineEmits<{
	rendered: [payload: { syntax: string; svg: string }];
	failed: [payload: { syntax: string; error: string }];
	approve: [];
	convert: [];
	regenerate: [kind: Exclude<AipptVisualKind, 'TEXT'>];
}>();

const previewRef = ref<HTMLDivElement>();
const rendering = ref(false);
const renderError = ref('');
const currentSyntax = ref('');
const currentSvg = ref('');
const evidenceVisible = ref(false);
const targetKind = ref<Exclude<AipptVisualKind, 'TEXT'>>(props.slide.visual!.kind as Exclude<AipptVisualKind, 'TEXT'>);

const visualKindOptions = AIPPT_NON_TEXT_VISUAL_OPTIONS.map((item) => ({ value: item.kind, label: item.label }));

const visual = computed(() => props.slide.visual!);
const evidence = computed(() => {
	const data = visual.value.data;
	return [
		...(data?.categories?.map((item) => item.sourceRef) ?? []),
		...(data?.series?.flatMap((item) => item.sourceRefs) ?? []),
		...(data?.nodes?.map((item) => item.sourceRef) ?? []),
		...(data?.edges?.map((item) => item.sourceRef) ?? []),
	].filter((value, index, values) => value && values.indexOf(value) === index);
});

async function render(): Promise<void> {
	if (rendering.value) return;
	rendering.value = true;
	renderError.value = '';
	currentSvg.value = '';
	try {
		currentSyntax.value = withoutAipptInfographicTitle(visual.value.syntax || buildAipptInfographicSyntax(props.slide, props.theme));
		currentSvg.value = await renderAipptInfographicSvg(currentSyntax.value);
		await nextTick();
		if (previewRef.value) previewRef.value.innerHTML = currentSvg.value;
		emit('rendered', { syntax: currentSyntax.value, svg: currentSvg.value });
	} catch (reason: unknown) {
		renderError.value = reason instanceof Error && reason.message ? reason.message : t('aippt.infographicRenderingFailed');
		emit('failed', { syntax: currentSyntax.value, error: renderError.value });
	} finally {
		rendering.value = false;
	}
}

watch(
	() => [props.slide.index, props.slide.visual?.kind, props.slide.visual?.data],
	() => {
		targetKind.value = props.slide.visual!.kind as Exclude<AipptVisualKind, 'TEXT'>;
		void render();
	},
	{ deep: true }
);
onMounted(render);
</script>

<template>
	<section class="flex min-h-0 flex-1 flex-col overflow-hidden border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]">
		<header class="flex shrink-0 items-start justify-between gap-4 border-b border-[var(--el-border-color-lighter)] px-5 py-4">
			<div class="min-w-0">
				<div class="flex items-center gap-2">
					<el-tag effect="plain">{{ t('aippt.slideNumber', { number: slide.index }) }}</el-tag>
					<el-tag type="success" effect="plain">{{ visual.kind }}</el-tag>
				</div>
				<h2 class="mb-0 mt-2 truncate text-lg font-semibold">{{ slide.title }}</h2>
				<p class="mb-0 mt-1 text-sm text-[var(--el-text-color-secondary)]">{{ visual.reason }}</p>
			</div>
			<el-button :icon="View" text @click="evidenceVisible = !evidenceVisible">{{
				evidenceVisible ? t('aippt.hideEvidence') : t('aippt.showEvidence')
			}}</el-button>
		</header>

		<div v-if="evidenceVisible" class="shrink-0 border-b border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-lighter)] px-5 py-3">
			<ul class="m-0 grid gap-1 pl-5 text-sm text-[var(--el-text-color-regular)]">
				<li v-for="item in evidence" :key="item">{{ item }}</li>
			</ul>
		</div>

		<div v-loading="rendering" class="min-h-0 flex-1 overflow-auto p-5">
			<el-alert
				v-if="renderError"
				type="error"
				show-icon
				:closable="false"
				:title="t('aippt.infographicRenderingFailed')"
				:description="renderError"
			/>
			<div v-show="!renderError" ref="previewRef" class="mx-auto min-h-[420px] max-w-[1000px] overflow-hidden bg-white" />
		</div>

		<footer
			class="flex shrink-0 items-center justify-between gap-4 border-t border-[var(--el-border-color-lighter)] px-5 py-3 max-md:flex-col max-md:items-stretch"
		>
			<span class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.confirmationInsertsOneSvgElementIntoPptxYouCan') }}</span>
			<div class="flex justify-end gap-2">
				<el-button :icon="Refresh" :disabled="busy || rendering" @click="render">{{ t('aippt.renderAgain') }}</el-button>
				<el-select v-model="targetKind" class="!w-36" :disabled="busy" :aria-label="t('aippt.selectSemanticVisualizationType')">
					<el-option v-for="option in visualKindOptions" :key="option.value" :label="option.label" :value="option.value" />
				</el-select>
				<el-button :disabled="busy" @click="emit('regenerate', targetKind)">{{ t('aippt.generateAgain') }}</el-button>
				<el-button :disabled="busy" @click="emit('convert')">{{ t('aippt.useTextOnly') }}</el-button>
				<el-button type="primary" :loading="busy" :disabled="Boolean(renderError) || !currentSvg" @click="emit('approve')">{{
					t('aippt.confirmInfographic')
				}}</el-button>
			</div>
		</footer>
	</section>
</template>

<style scoped>
:deep(.el-loading-mask) {
	background-color: color-mix(in srgb, var(--el-bg-color) 88%, transparent);
}

:deep(svg) {
	display: block;
	max-width: 100%;
	height: auto;
}
</style>
