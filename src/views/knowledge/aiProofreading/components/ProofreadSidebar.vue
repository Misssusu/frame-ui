<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, nextTick, ref, watch } from 'vue';
import { ArrowDown, ArrowRight, EditPen } from '@element-plus/icons-vue';
import { whenever } from '@vueuse/core';
import ProofreadIssueCard from './ProofreadIssueCard.vue';
import type { ProofreadingHit, ProofreadingIssueGroup } from '../types';

type CategoryTab = { key: string; label: string };

const props = withDefaults(
	defineProps<{
		categories: CategoryTab[];
		activeCategory: string;
		pendingGroups: ProofreadingIssueGroup[];
		unlocatedGroups: ProofreadingIssueGroup[];
		processedGroups: ProofreadingIssueGroup[];
		activeHitId?: string;
		statusLabel: string;
		statusTime?: string;
		saveLabel?: string;
		disabled?: boolean;
		expandProcessed?: boolean;
	}>(),
	{
		activeHitId: '',
		statusTime: '',
		saveLabel: '',
		disabled: false,
		expandProcessed: false,
	}
);

const emit = defineEmits<{
	categoryChange: [category: string];
	hitActivate: [hit: ProofreadingHit];
	hitNavigate: [payload: { hit: ProofreadingHit; step: number }];
	applyCurrent: [hit: ProofreadingHit];
	applyAll: [group: ProofreadingIssueGroup];
	ignore: [hit: ProofreadingHit];
	markManual: [hit: ProofreadingHit];
	copySuggestion: [group: ProofreadingIssueGroup];
}>();

const sidebarBodyRef = ref<HTMLElement | null>(null);
const processedExpanded = ref(props.expandProcessed);

const hasVisibleGroups = computed(() => props.pendingGroups.length > 0 || props.unlocatedGroups.length > 0 || props.processedGroups.length > 0);

const onCategoryChange = (value: string | number) => emit('categoryChange', String(value));

whenever(
	() => props.expandProcessed,
	() => (processedExpanded.value = true)
);

watch(
	() => props.activeHitId,
	async (hitId) => {
		if (!hitId) return;
		await nextTick();
		const selector = `[data-proofread-hit-ids~="${CSS.escape(hitId)}"]`;
		sidebarBodyRef.value?.querySelector<HTMLElement>(selector)?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
	}
);
</script>

<template>
	<aside
		class="flex h-full min-h-0 flex-[0_0_31rem] flex-col bg-gray-50/70 dark:bg-[var(--next-bg-topBar)] max-[1380px]:flex-[0_0_28rem] max-[1180px]:h-[36rem] max-[1180px]:w-full max-[1180px]:flex-auto"
	>
		<header class="border-b border-gray-200 bg-white px-4 pb-0 pt-3 dark:border-[var(--next-border-color)] dark:bg-[var(--next-bg-topBar)]">
			<div class="flex items-start justify-between gap-4">
				<div>
					<h2 class="m-0 text-base font-semibold text-gray-900 dark:text-white">{{ t('aiProofreading.checkAnnotations') }}</h2>
					<p class="mb-0 mt-1 text-xs text-gray-400">{{ t('aiProofreading.selectATextMarkerOrCardToProcessEach') }}</p>
				</div>
				<div class="min-w-0 text-right text-xs">
					<p class="m-0 truncate text-gray-500 dark:text-gray-400">
						{{ statusLabel }}<template v-if="statusTime"> · {{ statusTime }}</template>
					</p>
					<p v-if="saveLabel" class="mb-0 mt-1 text-gray-400">{{ saveLabel }}</p>
				</div>
			</div>

			<el-tabs :model-value="activeCategory" class="mt-2" @tab-change="onCategoryChange">
				<el-tab-pane v-for="category in categories" :key="category.key" :name="category.key" :label="category.label" />
			</el-tabs>
		</header>

		<div ref="sidebarBodyRef" class="min-h-0 flex-1 overflow-y-auto px-3 py-3">
			<section v-if="pendingGroups.length">
				<h3 class="mb-2 mt-0 px-1 text-xs font-semibold tracking-wide text-gray-500 dark:text-gray-400">{{ t('aiProofreading.pending') }}</h3>
				<div class="space-y-2.5">
					<div v-for="group in pendingGroups" :key="`pending-${group.id}`" :data-proofread-hit-ids="group.hits.map((hit) => hit.id).join(' ')">
						<ProofreadIssueCard
							:group="group"
							:active-hit-id="activeHitId"
							:disabled="disabled"
							@activate="emit('hitActivate', $event)"
							@navigate="emit('hitNavigate', $event)"
							@apply-current="emit('applyCurrent', $event)"
							@apply-all="emit('applyAll', $event)"
							@ignore="emit('ignore', $event)"
						/>
					</div>
				</div>
			</section>

			<section v-if="unlocatedGroups.length" :class="pendingGroups.length ? 'mt-5' : ''">
				<div class="mb-2 px-1">
					<h3 class="m-0 text-xs font-semibold tracking-wide text-amber-700 dark:text-amber-300">{{ t('aiProofreading.notLocated') }}</h3>
					<p class="mb-0 mt-1 text-xs leading-5 text-gray-400">{{ t('aiProofreading.theTextChangedOrTheAnchorIsNotUnique') }}</p>
				</div>
				<div class="space-y-2.5">
					<ProofreadIssueCard
						v-for="group in unlocatedGroups"
						:key="`unlocated-${group.id}`"
						:group="group"
						:active-hit-id="activeHitId"
						:disabled="disabled"
						mode="unlocated"
						@ignore="emit('ignore', $event)"
						@mark-manual="emit('markManual', $event)"
						@copy-suggestion="emit('copySuggestion', $event)"
					/>
				</div>
			</section>

			<section v-if="processedGroups.length" :class="pendingGroups.length || unlocatedGroups.length ? 'mt-5' : ''">
				<button
					type="button"
					:aria-expanded="processedExpanded"
					class="flex w-full items-center gap-1 rounded px-1 py-1 text-left text-xs font-semibold tracking-wide text-gray-500 hover:text-gray-700 dark:text-gray-400 dark:hover:text-gray-200"
					@click="processedExpanded = !processedExpanded"
				>
					<el-icon><ArrowDown v-if="processedExpanded" /><ArrowRight v-else /></el-icon>{{ t('aiProofreading.processed') }}
				</button>
				<div v-if="processedExpanded" class="mt-2 space-y-2.5">
					<ProofreadIssueCard
						v-for="group in processedGroups"
						:key="`processed-${group.id}`"
						:group="group"
						:active-hit-id="activeHitId"
						mode="processed"
					/>
				</div>
			</section>

			<div v-if="!hasVisibleGroups" class="flex min-h-56 flex-col items-center justify-center px-6 text-center">
				<div
					class="mb-3 flex h-10 w-10 items-center justify-center rounded-full border border-blue-100 bg-blue-50 text-blue-500 dark:border-blue-900 dark:bg-blue-950/30"
				>
					<el-icon><EditPen /></el-icon>
				</div>
				<p class="m-0 text-sm font-medium text-gray-600 dark:text-gray-300">{{ t('aiProofreading.noAnnotationsInThisCategory') }}</p>
				<p class="mb-0 mt-2 text-xs leading-5 text-gray-400">{{ t('aiProofreading.uploadADocumentAndStartACheckSuggestionsAppear') }}</p>
			</div>
		</div>

		<footer
			class="border-t border-gray-200 bg-white px-4 py-3 text-xs text-gray-400 dark:border-[var(--next-border-color)] dark:bg-[var(--next-bg-topBar)]"
		>
			{{ t('aiProofreading.suggestionsAreForReferenceOnlyCheckThemAgainstThe') }}
		</footer>
	</aside>
</template>
