<script setup lang="ts" name="PosterPreview">
import { CircleCheckFilled, Download, FullScreen, Minus, Plus } from '@element-plus/icons-vue';
import { useDebounceFn, useResizeObserver } from '@vueuse/core';
import { ElMessage } from 'element-plus';
import { toPng } from 'html-to-image';
import { useI18n } from 'vue-i18n';
import { POSTER_BASE_WIDTH } from '../types';

interface Props {
	posterGenerated: boolean;
	templateCode?: string;
}

const props = defineProps<Props>();

const posterStageRef = useTemplateRef<HTMLElement>('posterStage');
const posterContentRef = useTemplateRef<HTMLElement>('posterContent');
const { t } = useI18n();

const zoom = shallowRef(0.6);
const posterNaturalHeight = shallowRef(760);
const manualZoom = shallowRef(false);

const hasContent = computed(() => Boolean(props.templateCode?.trim()));
const zoomLabel = computed(() => `${Math.round(zoom.value * 100)}%`);
const scaleShellStyle = computed(() => ({
	width: `${POSTER_BASE_WIDTH * zoom.value}px`,
	height: `${posterNaturalHeight.value * zoom.value}px`,
}));
const posterContentStyle = computed(() => ({
	width: `${POSTER_BASE_WIDTH}px`,
	transform: `scale(${zoom.value})`,
}));

function setZoom(nextZoom: number) {
	zoom.value = Math.min(1.2, Math.max(0.2, Number(nextZoom.toFixed(2))));
}

function zoomOut() {
	manualZoom.value = true;
	setZoom(zoom.value - 0.1);
}

function zoomIn() {
	manualZoom.value = true;
	setZoom(zoom.value + 0.1);
}

function measurePoster() {
	const content = posterContentRef.value;
	if (!content) return;
	posterNaturalHeight.value = Math.max(content.scrollHeight, content.offsetHeight, 1);
}

function fitZoom() {
	const stage = posterStageRef.value;
	if (!stage || !hasContent.value) return;

	const availableWidth = Math.max(stage.clientWidth - 48, 120);
	const availableHeight = Math.max(stage.clientHeight - 48, 180);
	setZoom(Math.min(availableWidth / POSTER_BASE_WIDTH, availableHeight / posterNaturalHeight.value, 1));
}

// 手动缩放时只更新自然高度让滚动区跟随，不覆盖用户设定的比例
async function refreshLayout() {
	await nextTick();
	measurePoster();
	if (!manualZoom.value) fitZoom();
}

function fitToWindow() {
	manualZoom.value = false;
	refreshLayout();
}

async function exportPosterImage() {
	if (!props.posterGenerated) return;

	const content = posterContentRef.value;
	const posterElement = content
		? (Array.from(content.children).find((element) => element.tagName !== 'STYLE') as HTMLElement | undefined)
		: undefined;
	if (!posterElement) {
		ElMessage.error(t('poster.exportNotFound'));
		return;
	}

	try {
		const dataUrl = await toPng(posterElement, { cacheBust: true, pixelRatio: 2 });
		const link = document.createElement('a');
		link.download = `poster-${Date.now()}.png`;
		link.href = dataUrl;
		link.click();
		ElMessage.success(t('poster.exportSuccess'));
	} catch {
		ElMessage.error(t('poster.exportFailed'));
	}
}

const exportPoster = useDebounceFn(exportPosterImage, 500);

watch(
	() => props.templateCode,
	(code) => {
		// 只有内容清空（开始新一轮生成）才恢复自动适配，SSE 增量 chunk 不重置手动缩放
		if (!code?.trim()) manualZoom.value = false;
		refreshLayout();
	},
	{ immediate: true, flush: 'post' }
);

useResizeObserver(posterStageRef, () => {
	if (!manualZoom.value) fitZoom();
});

// contenteditable 编辑或图片加载改变海报高度时，重新测量并按需适配
useResizeObserver(posterContentRef, refreshLayout);
</script>

<template>
	<section class="flex h-full min-h-0 flex-col overflow-hidden bg-base-100">
		<header class="flex h-[76px] flex-none items-center gap-3 border-b border-base-300/70 px-5 sm:px-6">
			<h2 class="text-base font-semibold text-base-content">{{ t('poster.preview') }}</h2>

			<div class="ml-auto flex items-center gap-2">
				<div class="join">
					<button type="button" class="btn btn-sm join-item px-3" :aria-label="t('poster.zoomOut')" :disabled="!hasContent" @click="zoomOut">
						<el-icon><Minus /></el-icon>
					</button>
					<span class="btn btn-sm join-item min-w-16 cursor-default bg-base-100 font-normal">{{ zoomLabel }}</span>
					<button type="button" class="btn btn-sm join-item px-3" :aria-label="t('poster.zoomIn')" :disabled="!hasContent" @click="zoomIn">
						<el-icon><Plus /></el-icon>
					</button>
				</div>

				<button type="button" class="btn btn-sm btn-outline gap-2" :disabled="!hasContent" @click="fitToWindow">
					<el-icon><FullScreen /></el-icon>
					<span class="hidden 2xl:inline">{{ t('poster.fitWindow') }}</span>
				</button>
			</div>
		</header>

		<div ref="posterStage" class="poster-stage min-h-0 flex-1 overflow-auto bg-base-200/55 p-6">
			<div v-if="hasContent" class="poster-scale-shell" :style="scaleShellStyle">
				<div
					ref="posterContent"
					class="poster-content"
					:style="posterContentStyle"
					contenteditable="true"
					spellcheck="false"
					v-html="templateCode"
				></div>
			</div>

			<el-empty v-else class="m-auto" :description="t('poster.emptyDescription')" :image-size="96" />
		</div>

		<footer class="flex h-[76px] flex-none items-center gap-4 border-t border-base-300/70 px-5 sm:px-6">
			<div class="flex min-w-0 items-center gap-2 text-sm text-base-content/50">
				<el-icon :class="posterGenerated ? 'text-success' : 'text-base-content/35'"><CircleCheckFilled /></el-icon>
				<span class="truncate">{{ posterGenerated ? t('poster.exportReady') : t('poster.exportWaiting') }}</span>
			</div>

			<button type="button" class="btn btn-sm btn-outline ml-auto gap-2" :disabled="!posterGenerated" @click="exportPoster">
				<el-icon><Download /></el-icon>
				{{ t('poster.export') }}
			</button>
		</footer>
	</section>
</template>

<style scoped>
.poster-stage {
	display: flex;
	align-items: flex-start;
	justify-content: center;
}

.poster-scale-shell {
	position: relative;
	flex: none;
}

.poster-content {
	position: absolute;
	top: 0;
	left: 0;
	transform-origin: top left;
	background: transparent;
	outline: none;
}

.poster-content:focus-visible {
	outline: 2px solid var(--el-color-primary-light-5);
	outline-offset: 4px;
}
</style>
