<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { ArrowDown, ArrowRight, CircleCheck, Clock, Document, EditPen, Loading, MagicStick, Refresh, WarningFilled } from '@element-plus/icons-vue';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import { useMessage } from '/@/hooks/message';
import type { AiTenderId, AiTenderRun, AiTenderSection, AiTenderVisual } from '/@/types/aiTender';
import TenderInfographicCard from './TenderInfographicCard.vue';

interface Props {
	sections: AiTenderSection[];
	visuals?: AiTenderVisual[];
	activeSectionId?: AiTenderId | null;
	run?: AiTenderRun | null;
	saving?: boolean;
	busy?: boolean;
	retrying?: boolean;
	contentLoading?: boolean;
	allowRetry?: boolean;
	disabled?: boolean;
}

interface Emits {
	select: [sectionId: AiTenderId];
	save: [sectionId: AiTenderId, content: string];
	'generate-section': [sectionId: AiTenderId];
	'generate-all': [];
	'retry-all': [];
	'dirty-change': [dirty: boolean];
	'visual-rendered': [visualId: AiTenderId, png: Blob];
	'visual-failed': [visualId: AiTenderId];
	'visual-toggle': [visualId: AiTenderId, enabled: boolean];
	'visual-delete': [visualId: AiTenderId];
}

interface SectionTreeNode extends Omit<AiTenderSection, 'children'> {
	children: SectionTreeNode[];
}

interface SectionRow {
	section: SectionTreeNode;
	depth: number;
	isLeaf: boolean;
}

type WritingStatus = 'COMPLETED' | 'RUNNING' | 'FAILED' | 'PENDING' | 'GROUP';

const props = withDefaults(defineProps<Props>(), {
	activeSectionId: null,
	run: null,
	saving: false,
	busy: false,
	retrying: false,
	contentLoading: false,
	allowRetry: false,
	disabled: false,
	visuals: () => [],
});
const emit = defineEmits<Emits>();

const MAX_WRITE_ALL_LEAVES = 100;
const MAX_SECTION_CONTENT_LENGTH = 500_000;
const draftContent = shallowRef('');
const editing = shallowRef(false);
const collapsedSectionIds = shallowRef<Set<AiTenderId>>(new Set());
const sectionTree = computed(() => buildSectionTree(props.sections));
const allSectionRows = computed(() => flattenSectionTree(sectionTree.value));
const sectionRows = computed(() => flattenVisibleSectionTree(sectionTree.value, collapsedSectionIds.value));
const leafRows = computed(() => allSectionRows.value.filter((row) => row.isLeaf));
const presentedLeafRows = computed(() => leafRows.value.map((row) => ({ row, status: sectionStatus(row) })));
const completedLeafRows = computed(() => presentedLeafRows.value.filter(({ status }) => status === 'COMPLETED'));
const runningLeafRows = computed(() => presentedLeafRows.value.filter(({ status }) => status === 'RUNNING'));
const failedLeafRows = computed(() => presentedLeafRows.value.filter(({ status }) => status === 'FAILED'));
const pendingLeafRows = computed(() => presentedLeafRows.value.filter(({ status }) => status === 'PENDING'));
const unfinishedLeafRows = computed(() => presentedLeafRows.value.filter(({ status }) => status !== 'COMPLETED').map(({ row }) => row));
const activeRow = computed(
	() => allSectionRows.value.find((row) => row.section.id === props.activeSectionId) ?? leafRows.value[0] ?? allSectionRows.value[0] ?? null
);
const activeContent = computed(() => activeRow.value?.section.contentMd ?? '');
const activeVisual = computed(() => props.visuals.find((visual) => visual.sectionId === activeRow.value?.section.id) ?? null);
const activeStatus = computed<WritingStatus>(() => (activeRow.value ? sectionStatus(activeRow.value) : 'PENDING'));
const isDirty = computed(() => draftContent.value !== activeContent.value);
const canGenerateAll = computed(() => unfinishedLeafRows.value.length > 0 && unfinishedLeafRows.value.length <= MAX_WRITE_ALL_LEAVES);
const contentTooLong = computed(() => draftContent.value.length > MAX_SECTION_CONTENT_LENGTH);
const editorDisabled = computed(() => props.disabled || props.saving || props.busy || props.contentLoading);
const completionPercentage = computed(() => (leafRows.value.length ? Math.round((completedLeafRows.value.length / leafRows.value.length) * 100) : 0));
const batchActionLabel = computed(() => {
	if (props.allowRetry || failedLeafRows.value.length) return t('aiTender.retryUnfinishedChapters');
	return unfinishedLeafRows.value.length ? t('aiTender.generateUnfinishedChaptersWithAi') : t('aiTender.allChaptersComplete');
});

watchImmediate(
	() => [activeRow.value?.section.id, activeContent.value] as const,
	([, content], previous) => {
		draftContent.value = content;
		if (previous?.[0] !== activeRow.value?.section.id) editing.value = false;
	}
);
watchImmediate(isDirty, (dirty) => emit('dirty-change', dirty));

function buildSectionTree(sections: readonly AiTenderSection[]): SectionTreeNode[] {
	const nodes = new Map<AiTenderId, SectionTreeNode>();
	const orderedNodes: SectionTreeNode[] = [];

	function collect(items: readonly AiTenderSection[], fallbackParentId: AiTenderId | null, fallbackLevel: number): void {
		for (const section of items) {
			const id = String(section.id);
			if (nodes.has(id)) continue;
			const node: SectionTreeNode = {
				...section,
				id,
				parentId: section.parentId == null ? fallbackParentId : String(section.parentId),
				sourceItemId: section.sourceItemId == null ? null : String(section.sourceItemId),
				level: Number(section.level ?? fallbackLevel),
				sortOrder: Number(section.sortOrder ?? orderedNodes.length),
				children: [],
			};
			nodes.set(id, node);
			orderedNodes.push(node);
			collect(section.children ?? [], id, node.level + 1);
		}
	}

	collect(sections, null, 1);
	const roots: SectionTreeNode[] = [];
	for (const node of orderedNodes) {
		const parent = node.parentId ? nodes.get(node.parentId) : undefined;
		if (parent && parent !== node) parent.children.push(node);
		else roots.push(node);
	}
	sortSectionTree(roots);
	return roots;
}

function sortSectionTree(sections: SectionTreeNode[]): void {
	sections.sort((left, right) => left.sortOrder - right.sortOrder);
	for (const section of sections) sortSectionTree(section.children);
}

function flattenSectionTree(sections: readonly SectionTreeNode[], depth = 0): SectionRow[] {
	return sections.flatMap((section) => [
		{ section, depth, isLeaf: section.children.length === 0 },
		...flattenSectionTree(section.children, depth + 1),
	]);
}

function flattenVisibleSectionTree(sections: readonly SectionTreeNode[], collapsedIds: ReadonlySet<AiTenderId>, depth = 0): SectionRow[] {
	return sections.flatMap((section) => {
		const row = { section, depth, isLeaf: section.children.length === 0 };
		if (row.isLeaf || collapsedIds.has(section.id)) return [row];
		return [row, ...flattenVisibleSectionTree(section.children, collapsedIds, depth + 1)];
	});
}

function sectionStatus(row: SectionRow): WritingStatus {
	if (!row.isLeaf) return 'GROUP';
	if (row.section.writeStatus === 'COMPLETED') return 'COMPLETED';
	const run = props.run;
	if (!run || (run.runType !== 'WRITE_SECTION' && run.runType !== 'WRITE_ALL')) return 'PENDING';
	const belongsToRun = run.sectionId === row.section.id || row.section.lastRunId === run.runId;
	if (!belongsToRun) return 'PENDING';
	if (run.status === 'PENDING' || run.status === 'RUNNING') return 'RUNNING';
	if (run.status === 'FAILED') return 'FAILED';
	return 'PENDING';
}

function statusLabel(status: WritingStatus): string {
	return {
		COMPLETED: t('aiTender.completed'),
		RUNNING: t('aiTender.inProgress'),
		FAILED: t('aiTender.generationFailed'),
		PENDING: t('aiTender.awaitingGeneration'),
		GROUP: '',
	}[status];
}

function statusClasses(status: WritingStatus): string {
	switch (status) {
		case 'COMPLETED':
			return 'bg-[var(--el-color-success-light-9)] text-[var(--el-color-success)]';
		case 'RUNNING':
			return 'bg-[var(--el-color-primary-light-9)] text-[var(--el-color-primary)]';
		case 'FAILED':
			return 'bg-[var(--el-color-danger-light-9)] text-[var(--el-color-danger)]';
		default:
			return 'bg-[var(--el-fill-color)] text-[var(--el-text-color-secondary)]';
	}
}

function sectionTitle(section: SectionTreeNode): string {
	const sectionNo = section.sectionNo?.trim();
	const title = section.title.trim();
	if (!sectionNo) return title;
	return title.replace(new RegExp(`^${escapeRegExp(sectionNo)}[\\s、.．-]*`), '') || title;
}

function escapeRegExp(value: string): string {
	return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function toggleSection(row: SectionRow): void {
	if (row.isLeaf) {
		selectSection(row.section.id);
		return;
	}
	const next = new Set(collapsedSectionIds.value);
	if (next.has(row.section.id)) next.delete(row.section.id);
	else next.add(row.section.id);
	collapsedSectionIds.value = next;
}

function selectSection(sectionId: AiTenderId): void {
	if (isDirty.value && sectionId !== activeRow.value?.section.id) {
		useMessage().warning(t('aiTender.thisChapterHasUnsavedTextSaveItBeforeSelecting'));
		return;
	}
	emit('select', sectionId);
}

function saveActiveSection(): void {
	const row = activeRow.value;
	if (!row?.isLeaf || editorDisabled.value || contentTooLong.value) return;
	emit('save', row.section.id, draftContent.value);
}

function generateActiveSection(): void {
	const row = activeRow.value;
	if (!row?.isLeaf || editorDisabled.value) return;
	emit('generate-section', row.section.id);
}

function generateAllSections(): void {
	if (editorDisabled.value || !canGenerateAll.value || isDirty.value) return;
	emit('generate-all');
}

function retryIncompleteSections(): void {
	if (props.retrying || props.saving || isDirty.value) return;
	if (props.allowRetry) emit('retry-all');
	else generateAllSections();
}

function handleVisualRendered(visualId: AiTenderId, png: Blob): void {
	emit('visual-rendered', visualId, png);
}

function handleVisualToggle(visualId: AiTenderId, enabled: boolean): void {
	emit('visual-toggle', visualId, enabled);
}
</script>

<template>
	<section class="flex h-full min-h-0 flex-col overflow-hidden bg-[var(--el-bg-color)]">
		<header class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[900px]:flex-wrap">
			<div
				class="writing-summary flex min-w-0 flex-wrap items-center gap-x-5 gap-y-1.5 text-[11px]"
				:aria-label="t('aiTender.chapterWritingProgress')"
			>
				<span class="inline-flex items-center gap-1.5 text-[var(--el-text-color-regular)]">
					<i class="block size-2 rounded-full bg-[var(--el-color-success)]"></i>{{ t('aiTender.completed')
					}}<strong>{{ completedLeafRows.length }} / {{ leafRows.length }}</strong>
				</span>
				<span class="inline-flex items-center gap-1.5 text-[var(--el-text-color-regular)]">
					<i class="block size-2 rounded-full bg-[var(--el-color-primary)]"></i>{{ t('aiTender.inProgress')
					}}<strong>{{ runningLeafRows.length }}</strong>
				</span>
				<span class="inline-flex items-center gap-1.5 text-[var(--el-text-color-regular)]">
					<i class="block size-2 rounded-full bg-[var(--el-text-color-placeholder)]"></i>{{ t('aiTender.awaitingGeneration')
					}}<strong>{{ pendingLeafRows.length }}</strong>
				</span>
				<span class="inline-flex items-center gap-1.5 text-[var(--el-text-color-regular)]">
					<i class="block size-2 rounded-full bg-[var(--el-color-danger)]"></i>{{ t('aiTender.failed') }}<strong>{{ failedLeafRows.length }}</strong>
				</span>
				<span class="font-mono font-semibold text-[var(--el-color-primary)]">{{ completionPercentage }}%</span>
			</div>
			<el-button
				type="primary"
				size="small"
				:icon="failedLeafRows.length || allowRetry ? Refresh : MagicStick"
				:loading="retrying || (busy && !allowRetry)"
				:disabled="disabled || saving || retrying || isDirty || (!allowRetry && !canGenerateAll)"
				:title="
					unfinishedLeafRows.length > MAX_WRITE_ALL_LEAVES
						? t('aiTender.batchGenerationSupportsAtMostUnfinishedLeafChapters', { value0: MAX_WRITE_ALL_LEAVES })
						: unfinishedLeafRows.length
						? t('aiTender.processUnfinishedLeafChapters', { value0: unfinishedLeafRows.length })
						: t('aiTender.allLeafChaptersAreComplete')
				"
				@click="retryIncompleteSections"
			>
				{{ batchActionLabel }}
			</el-button>
		</header>
		<el-progress class="mb-2 mt-1.5" :percentage="completionPercentage" :show-text="false" :stroke-width="4" status="success" />

		<p v-if="unfinishedLeafRows.length > MAX_WRITE_ALL_LEAVES" class="mb-3 mt-0 text-right text-xs text-[var(--el-color-warning)]" role="status">
			{{ t('aiTender.batchLimitExceeded', { count: unfinishedLeafRows.length, limit: MAX_WRITE_ALL_LEAVES }) }}
		</p>

		<div
			v-if="sectionRows.length"
			class="writing-grid grid min-h-0 flex-1 grid-cols-[minmax(280px,330px)_minmax(0,1fr)] overflow-hidden rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] max-[900px]:grid-cols-1"
		>
			<aside
				class="flex min-h-0 min-w-0 flex-col overflow-hidden border-r border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] max-[900px]:max-h-[280px] max-[900px]:border-b max-[900px]:border-r-0"
				:aria-label="t('aiTender.bidChapters')"
			>
				<div class="flex items-center justify-between gap-2 border-b border-[var(--el-border-color-lighter)] px-4 py-2.5">
					<strong class="text-sm font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.chapterContents') }}</strong>
					<span class="text-[11px] text-[var(--el-text-color-secondary)]">{{ t('aiTender.writableChapterCount', { count: leafRows.length }) }}</span>
				</div>
				<nav class="min-h-0 flex-1 overflow-y-auto overscroll-contain px-2 py-2 [scrollbar-gutter:stable]">
					<button
						v-for="row in sectionRows"
						:key="row.section.id"
						type="button"
						class="group relative flex min-h-10 w-full cursor-pointer items-center gap-2 rounded-md border-0 bg-transparent py-2 pr-2 text-left transition-colors duration-150 focus-visible:outline focus-visible:outline-2 focus-visible:outline-[var(--el-color-primary-light-5)]"
						:class="[
							activeRow?.section.id === row.section.id
								? 'bg-[var(--el-color-primary-light-9)] text-[var(--el-color-primary)] before:absolute before:inset-y-1.5 before:left-0 before:w-[3px] before:rounded-full before:bg-[var(--el-color-primary)] before:content-[\'\']'
								: 'hover:bg-[var(--el-fill-color-light)]',
							!row.isLeaf ? 'font-semibold text-[var(--el-text-color-primary)]' : 'text-[var(--el-text-color-regular)]',
						]"
						:style="{ paddingLeft: `${8 + row.depth * 16}px` }"
						:aria-current="activeRow?.section.id === row.section.id ? 'true' : undefined"
						@click="toggleSection(row)"
					>
						<el-icon v-if="!row.isLeaf" class="shrink-0 text-[var(--el-text-color-placeholder)]" :size="12">
							<ArrowRight v-if="collapsedSectionIds.has(row.section.id)" />
							<ArrowDown v-else />
						</el-icon>
						<span v-else class="w-3 shrink-0"></span>
						<span class="min-w-0 flex-1 truncate text-xs" :title="row.section.title">
							<span v-if="row.section.sectionNo" class="mr-1 font-mono text-[10px] text-[var(--el-text-color-placeholder)]">{{
								row.section.sectionNo
							}}</span>
							{{ sectionTitle(row.section) }}
						</span>
						<span
							v-if="row.isLeaf"
							class="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full px-1.5 py-0.5 text-[10px] font-semibold"
							:class="statusClasses(sectionStatus(row))"
						>
							<el-icon :size="12">
								<CircleCheck v-if="sectionStatus(row) === 'COMPLETED'" />
								<Loading v-else-if="sectionStatus(row) === 'RUNNING'" class="is-loading" />
								<WarningFilled v-else-if="sectionStatus(row) === 'FAILED'" />
								<Clock v-else />
							</el-icon>
							{{ statusLabel(sectionStatus(row)) }}
						</span>
					</button>
				</nav>
			</aside>

			<article v-if="activeRow" class="grid min-h-0 min-w-0 grid-rows-[auto_minmax(0,1fr)_auto] overflow-hidden bg-[var(--el-bg-color)]">
				<header class="flex items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] px-5 py-2.5">
					<div class="flex min-w-0 items-center gap-3">
						<span
							class="flex-none rounded-md bg-[var(--el-color-primary-light-9)] px-2 py-1.5 font-mono text-[11px] font-bold text-[var(--el-color-primary)]"
						>
							{{ activeRow.section.sectionNo || `L${activeRow.section.level}` }}
						</span>
						<h3 class="m-0 truncate text-[15px] font-semibold text-[var(--el-text-color-primary)]">{{ sectionTitle(activeRow.section) }}</h3>
						<span
							v-if="activeRow.isLeaf"
							class="inline-flex items-center gap-1 whitespace-nowrap rounded-full px-1.5 py-0.5 text-[10px] font-semibold"
							:class="statusClasses(activeStatus)"
						>
							<el-icon :size="12">
								<CircleCheck v-if="activeStatus === 'COMPLETED'" />
								<Loading v-else-if="activeStatus === 'RUNNING'" class="is-loading" />
								<WarningFilled v-else-if="activeStatus === 'FAILED'" />
								<Clock v-else />
							</el-icon>
							{{ statusLabel(activeStatus) }}
						</span>
					</div>
					<div v-if="activeRow.isLeaf && !disabled" class="flex shrink-0 gap-2">
						<el-button v-if="!editing" :icon="EditPen" :disabled="busy || contentLoading" @click="editing = true">{{
							t('aiTender.editText')
						}}</el-button>
						<el-button v-else :disabled="saving" @click="editing = false">{{ t('aiTender.previewText') }}</el-button>
						<el-button
							type="primary"
							plain
							:icon="activeStatus === 'FAILED' ? Refresh : MagicStick"
							:loading="busy"
							:disabled="saving || isDirty"
							@click="generateActiveSection"
						>
							{{
								activeStatus === 'FAILED'
									? t('aiTender.retryThisChapter')
									: activeStatus === 'COMPLETED'
									? t('aiTender.generateAgain')
									: t('aiTender.generateThisChapter')
							}}
						</el-button>
					</div>
				</header>

				<div v-if="activeRow.isLeaf && editing && !disabled" class="min-h-0 overflow-hidden p-4">
					<textarea
						v-model="draftContent"
						class="box-border h-full min-h-0 w-full resize-none rounded-lg border border-[var(--el-border-color)] bg-[var(--el-bg-color)] px-7 py-6 font-[var(--el-font-family)] text-[15px] leading-[1.9] text-[var(--el-text-color-primary)] outline-none focus:border-[var(--el-color-primary)] focus:shadow-[0_0_0_3px_color-mix(in_srgb,var(--el-color-primary)_13%,transparent)] disabled:cursor-not-allowed disabled:bg-[var(--el-disabled-bg-color)] disabled:text-[var(--el-disabled-text-color)]"
						:disabled="saving || busy"
						:maxlength="MAX_SECTION_CONTENT_LENGTH"
						:aria-label="t('aiTender.textFor', { value0: activeRow.section.title })"
						:placeholder="t('aiTender.writeChapterTextHereOrUseAiToGenerate')"
					/>
				</div>
				<div v-else class="document-preview min-h-0 overflow-y-auto overscroll-contain px-8 py-6 [scrollbar-gutter:stable] max-[700px]:px-4">
					<p
						v-if="!activeRow.isLeaf"
						class="mb-3.5 mt-0 border-l-[3px] border-[var(--el-color-primary)] bg-[var(--el-color-primary-light-9)] px-3 py-2.5 text-xs text-[var(--el-text-color-secondary)]"
					>
						{{ t('aiTender.thisSectionContainsChildChaptersSelectAChapterOn') }}
					</p>
					<MdRenderer v-if="activeContent" :source="activeContent" />
					<TenderInfographicCard
						v-if="activeVisual && activeRow.isLeaf"
						:visual="activeVisual"
						:disabled="disabled"
						@rendered="handleVisualRendered"
						@failed="emit('visual-failed', $event)"
						@toggle="handleVisualToggle"
						@delete="emit('visual-delete', $event)"
					/>
					<div
						v-else
						v-loading="contentLoading"
						class="grid h-full min-h-[320px] place-items-center content-center gap-2 text-center text-[var(--el-text-color-placeholder)]"
					>
						<el-icon :size="32"><Document /></el-icon>
						<strong class="text-[var(--el-text-color-regular)]">{{
							contentLoading
								? t('aiTender.loadingChapterText')
								: activeStatus === 'RUNNING'
								? t('aiTender.aiIsWritingThisChapter')
								: t('aiTender.noTextGeneratedForThisChapter')
						}}</strong>
						<p class="m-0 text-xs">
							{{
								activeStatus === 'RUNNING'
									? t('aiTender.resultsSaveAutomaticallyAndAppearOnThisPage')
									: t('aiTender.generateOneChapterOrAllUnfinishedChapters')
							}}
						</p>
					</div>
				</div>

				<footer class="flex items-center justify-between gap-3 border-t border-[var(--el-border-color-lighter)] px-5 py-2">
					<span v-if="activeStatus === 'RUNNING'" class="inline-flex items-center gap-2 text-xs text-[var(--el-color-primary)]" aria-live="polite">
						<el-icon class="is-loading"><Loading /></el-icon>{{ t('aiTender.aiIsGeneratingContent')
						}}<template v-if="run">· {{ run.progress }}%</template>{{ t('aiTender.resultsSaveAutomatically') }}</span
					>
					<span v-else class="text-[11px] text-[var(--el-text-color-secondary)]">
						{{
							activeRow.isLeaf
								? t('aiTender.characters', { value0: draftContent.length.toLocaleString() })
								: t('aiTender.childChapters', { value0: activeRow.section.children.length })
						}}
					</span>
					<el-button
						v-if="activeRow.isLeaf && editing && !disabled"
						type="primary"
						:loading="saving"
						:disabled="busy || !isDirty || !draftContent.trim() || contentTooLong"
						@click="saveActiveSection"
						>{{ t('aiTender.saveDraft') }}</el-button
					>
				</footer>
			</article>
		</div>

		<div v-else class="grid min-h-[360px] place-items-center content-center gap-2.5 text-center text-[var(--el-text-color-placeholder)]">
			<el-icon :size="34"><Document /></el-icon>
			<strong class="text-[var(--el-text-color-regular)]">{{ t('aiTender.generateAndSaveTheBidOutlineFirst') }}</strong>
			<p class="m-0 text-[13px]">{{ t('aiTender.leafChaptersFromTheOutlineAppearHereForWriting') }}</p>
		</div>
	</section>
</template>

<style scoped>
.document-preview :deep(.ai-md) {
	max-width: 920px;
	margin: 0 auto;
}

.document-preview :deep(.cherry-markdown) {
	color: var(--el-text-color-primary);
	font-size: 15px;
	line-height: 1.9;
}
</style>
