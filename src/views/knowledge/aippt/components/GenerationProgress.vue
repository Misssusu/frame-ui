<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, nextTick, watch, useTemplateRef } from 'vue';
import { useScroll } from '@vueuse/core';
import { Check, Loading } from '@element-plus/icons-vue';
import type { AipptSlide } from '/@/types/aippt';

interface Props {
	kind: 'outline' | 'slides';
	outlineText?: string;
	contentPages?: readonly AipptSlide[];
	total?: number;
}
interface Emits {
	cancel: [];
}

interface SlideItem {
	title: string;
	text: string;
}

interface StreamSlide {
	index: number;
	title: string;
	items: SlideItem[];
}

const props = withDefaults(defineProps<Props>(), { outlineText: '', contentPages: () => [], total: 0 });
const emit = defineEmits<Emits>();
const outlineContentRef = useTemplateRef<HTMLElement>('outlineContent');
const slidesStreamRef = useTemplateRef<HTMLElement>('slidesStream');
const { y: outlineScrollY } = useScroll(outlineContentRef);
const { y: slidesScrollY } = useScroll(slidesStreamRef, { behavior: 'smooth' });
const slides = computed<StreamSlide[]>(() =>
	props.contentPages.map((slide) => ({
		index: slide.index,
		title: slide.title,
		items: (slide.items ?? []).map((item) => ({ title: item.title, text: item.text })),
	}))
);
const receivedCount = computed(() => slides.value.length);
const progressPercentage = computed(() => {
	if (!props.total) return 0;
	return Math.min(100, Math.round((receivedCount.value / props.total) * 100));
});
const statusTitle = computed(() => (props.kind === 'outline' ? t('aippt.generatingOutline') : t('aippt.generatingContentSlideBySlide')));
const statusDescription = computed(() =>
	props.kind === 'outline' ? t('aippt.receivingOutlineContentPleaseWait') : t('aippt.aiIsGeneratingPresentationContentPleaseWait')
);

watch(
	() => props.outlineText,
	async () => {
		await nextTick();
		if (!outlineContentRef.value) return;
		outlineScrollY.value = outlineContentRef.value.scrollHeight;
	}
);

watch(
	() => slides.value.length,
	async () => {
		await nextTick();
		if (!slidesStreamRef.value) return;
		slidesScrollY.value = slidesStreamRef.value.scrollHeight;
	}
);
</script>

<template>
	<section class="generation-progress" aria-live="polite">
		<header class="status-toolbar">
			<div class="status-summary">
				<el-icon class="is-loading status-icon" :size="18"><Loading /></el-icon>
				<strong>{{ statusTitle }}</strong>
				<span>{{ statusDescription }}</span>
			</div>
			<div v-if="kind === 'slides'" class="progress-summary">
				<span>{{ t('aippt.receivedSlideCount', { count: total ? `${receivedCount} / ${total}` : receivedCount }) }}</span>
				<el-progress class="generation-bar" :percentage="progressPercentage" :indeterminate="!total" :duration="2" :show-text="false" />
			</div>
			<div v-else class="progress-summary">
				<span>{{ t('aippt.receivingContent') }}</span>
				<el-progress class="generation-bar" :percentage="100" indeterminate :duration="2" :show-text="false" />
			</div>
			<el-button class="cancel-button" type="danger" link @click="emit('cancel')">{{ t('aippt.cancelGeneration') }}</el-button>
		</header>

		<div v-if="kind === 'outline'" class="outline-stream">
			<div class="content-columns outline-columns" aria-hidden="true">
				<span>{{ t('aippt.liveOutlineContent') }}</span>
				<span>{{ t('aippt.status') }}</span>
			</div>
			<pre v-if="outlineText" ref="outlineContent" class="outline-content">{{ outlineText }}</pre>
			<div v-else class="stream-empty">
				<el-icon class="is-loading" :size="18"><Loading /></el-icon>
				<span>{{ t('aippt.waitingForModelContent') }}</span>
			</div>
		</div>
		<div v-else class="slides-workspace">
			<div class="content-columns" aria-hidden="true">
				<span>{{ t('aippt.pageNumber') }}</span>
				<span>{{ t('aippt.slideTitlesAndContentSummaries') }}</span>
				<span>{{ t('aippt.status') }}</span>
			</div>
			<div ref="slidesStream" class="slides-stream">
				<div v-if="!slides.length" class="stream-empty">
					<el-icon class="is-loading" :size="18"><Loading /></el-icon>
					<span>{{ t('aippt.waitingForModelText') }}</span>
				</div>
				<article v-for="slide in slides" :key="slide.index" class="slide-row">
					<div class="slide-number">{{ slide.index }}</div>
					<div class="slide-content">
						<h3>{{ slide.title }}</h3>
						<ul v-if="slide.items.length">
							<li v-for="(item, index) in slide.items" :key="`${slide.index}-${index}`">
								<strong v-if="item.title">{{ item.title }}</strong
								><span v-if="item.title">：</span>{{ item.text }}
							</li>
						</ul>
					</div>
					<span class="slide-status"
						><el-icon><Check /></el-icon>{{ t('aippt.contentSlidesReceived') }}</span
					>
				</article>
				<div v-if="slides.length && (!total || slides.length < total)" class="stream-pending">
					<span>{{ slides.length + 1 }}</span>
					<div>
						<strong>{{ t('aippt.generatingTheNextSlide') }}</strong>
						<small>{{ t('aippt.contentAppearsInTheListWhenReceived') }}</small>
					</div>
					<span class="pending-status"
						><el-icon class="is-loading"><Loading /></el-icon>{{ t('aippt.generating') }}</span
					>
				</div>
			</div>
		</div>
	</section>
</template>

<style scoped>
.generation-progress {
	display: flex;
	height: 100%;
	min-height: 0;
	flex-direction: column;
	overflow: hidden;
	border: 1px solid var(--el-border-color-lighter);
	background: var(--el-bg-color);
}
.status-toolbar {
	display: grid;
	min-height: 68px;
	flex-shrink: 0;
	grid-template-columns: minmax(360px, 1fr) minmax(320px, 0.9fr) auto;
	align-items: center;
	gap: 28px;
	border-bottom: 1px solid var(--el-border-color-lighter);
	padding: 10px 20px;
}
.status-summary {
	display: flex;
	min-width: 0;
	align-items: center;
	gap: 10px;
}
.status-summary strong {
	flex-shrink: 0;
	color: var(--el-text-color-primary);
	font-size: 15px;
	font-weight: 600;
}
.status-summary span {
	min-width: 0;
	overflow: hidden;
	color: var(--el-text-color-secondary);
	font-size: 12px;
	text-overflow: ellipsis;
	white-space: nowrap;
}
.status-icon {
	flex: none;
	color: var(--el-color-primary);
}
.progress-summary {
	display: grid;
	min-width: 0;
	grid-template-columns: auto minmax(120px, 1fr);
	align-items: center;
	gap: 14px;
	color: var(--el-text-color-regular);
	font-size: 12px;
	font-variant-numeric: tabular-nums;
}
.generation-bar {
	min-width: 120px;
}
.cancel-button {
	justify-self: end;
}
.slides-workspace,
.outline-stream {
	display: flex;
	min-height: 0;
	flex: 1;
	flex-direction: column;
}
.content-columns {
	display: grid;
	height: 38px;
	flex-shrink: 0;
	grid-template-columns: 64px minmax(0, 1fr) 150px;
	align-items: center;
	border-bottom: 1px solid var(--el-border-color-lighter);
	background: var(--el-fill-color-extra-light);
	color: var(--el-text-color-secondary);
	font-size: 12px;
}
.content-columns span {
	padding: 0 20px;
}
.content-columns span:last-child {
	text-align: right;
}
.outline-columns {
	grid-template-columns: minmax(0, 1fr) 150px;
}
.outline-content {
	box-sizing: border-box;
	min-height: 0;
	flex: 1;
	overflow: auto;
	margin: 0;
	padding: 20px 24px 40px;
	color: var(--el-text-color-primary);
	font-family: 'JetBrains Mono', 'SFMono-Regular', Consolas, 'Microsoft YaHei', monospace;
	font-size: 14px;
	line-height: 1.75;
	tab-size: 2;
	white-space: pre-wrap;
	word-break: break-word;
}
.slides-stream {
	min-height: 0;
	flex: 1;
	overflow: auto;
	scroll-behavior: smooth;
}
.stream-empty {
	display: flex;
	min-height: 220px;
	flex: 1;
	align-items: center;
	justify-content: center;
	gap: 10px;
	color: var(--el-text-color-secondary);
	font-size: 13px;
}
.stream-empty :deep(.el-icon) {
	color: var(--el-color-primary);
}
.slide-row,
.stream-pending {
	display: grid;
	min-height: 112px;
	grid-template-columns: 64px minmax(0, 1fr) 150px;
	align-items: center;
	border-bottom: 1px solid var(--el-border-color-extra-light);
}
.slide-number {
	padding: 0 20px;
	color: var(--el-text-color-regular);
	font-size: 13px;
	font-variant-numeric: tabular-nums;
}
.slide-content {
	min-width: 0;
	padding: 18px 20px;
}
.slide-content h3 {
	margin: 0;
	color: var(--el-text-color-primary);
	font-size: 15px;
	font-weight: 600;
	line-height: 1.5;
}
.slide-content ul {
	display: grid;
	gap: 5px;
	margin: 8px 0 0;
	padding: 0;
	list-style: none;
	color: var(--el-text-color-regular);
	font-size: 13px;
	line-height: 1.55;
}
.slide-content li {
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
}
.slide-content strong {
	color: var(--el-text-color-primary);
	font-weight: 600;
}
.slide-status,
.pending-status {
	display: flex;
	align-items: center;
	justify-content: flex-end;
	gap: 5px;
	padding: 0 20px;
	color: var(--el-color-success);
	font-size: 12px;
	white-space: nowrap;
}
.stream-pending {
	min-height: 88px;
	background: var(--el-fill-color-extra-light);
}
.stream-pending > span:first-child {
	padding: 0 20px;
	color: var(--el-text-color-regular);
	font-size: 13px;
}
.stream-pending > div {
	display: grid;
	gap: 4px;
	padding: 14px 20px;
}
.stream-pending strong {
	color: var(--el-text-color-primary);
	font-size: 13px;
	font-weight: 600;
}
.stream-pending small {
	color: var(--el-text-color-secondary);
	font-size: 12px;
}
.pending-status {
	color: var(--el-color-primary);
}
@media (max-width: 1000px) {
	.status-toolbar {
		grid-template-columns: minmax(0, 1fr) auto;
		gap: 10px 20px;
	}
	.progress-summary {
		grid-column: 1 / -1;
		grid-row: 2;
	}
	.cancel-button {
		grid-column: 2;
		grid-row: 1;
	}
}
@media (max-width: 640px) {
	.status-toolbar {
		grid-template-columns: minmax(0, 1fr) auto;
		padding: 10px 14px;
	}
	.status-summary span {
		display: none;
	}
	.content-columns,
	.slide-row,
	.stream-pending {
		grid-template-columns: 44px minmax(0, 1fr);
	}
	.content-columns span {
		padding: 0 12px;
	}
	.content-columns span:last-child,
	.slide-status,
	.pending-status {
		display: none;
	}
	.slide-number,
	.stream-pending > span:first-child {
		padding: 0 12px;
	}
	.slide-content,
	.stream-pending > div {
		padding-right: 14px;
		padding-left: 12px;
	}
	.outline-columns {
		grid-template-columns: 1fr;
	}
	.outline-columns span:last-child {
		display: none;
	}
	.outline-content {
		padding: 16px;
	}
}
</style>
