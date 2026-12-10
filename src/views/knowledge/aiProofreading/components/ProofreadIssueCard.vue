<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed } from 'vue';
import { ArrowLeft, ArrowRight, CopyDocument } from '@element-plus/icons-vue';
import type { ProofreadingHit, ProofreadingIssueGroup } from '../types';

const props = withDefaults(
	defineProps<{
		group: ProofreadingIssueGroup;
		activeHitId?: string;
		mode?: 'pending' | 'unlocated' | 'processed';
		disabled?: boolean;
	}>(),
	{
		activeHitId: '',
		mode: 'pending',
		disabled: false,
	}
);

const emit = defineEmits<{
	activate: [hit: ProofreadingHit];
	navigate: [payload: { hit: ProofreadingHit; step: number }];
	applyCurrent: [hit: ProofreadingHit];
	applyAll: [group: ProofreadingIssueGroup];
	ignore: [hit: ProofreadingHit];
	markManual: [hit: ProofreadingHit];
	copySuggestion: [group: ProofreadingIssueGroup];
}>();

const actionableHits = computed(() => props.group.hits.filter((hit) => hit.anchorStatus === 'LOCATED' && hit.handleStatus === 'PENDING'));

const currentHit = computed(() => {
	const active = props.group.hits.find((hit) => hit.id === props.activeHitId);
	return active ?? actionableHits.value[0] ?? props.group.hits[0];
});

const hasMultipleActionableHits = computed(() => actionableHits.value.length > 1);
const canApplyCurrent = computed(
	() => Boolean(props.group.changeTo?.trim()) && currentHit.value?.handleStatus === 'PENDING' && currentHit.value.anchorStatus === 'LOCATED'
);
const canApplyAll = computed(() => Boolean(props.group.changeTo?.trim()) && hasMultipleActionableHits.value);

const suggestionText = computed(() =>
	props.group.changeTo?.trim()
		? t('aiProofreading.suggestedReplacement', { value0: props.group.changeTo.trim() })
		: props.group.suggestion?.trim() || props.group.description?.trim() || t('aiProofreading.checkAgainstTheSourceManually')
);

const processedStatusLabel = computed(() => {
	const labels = new Set(
		props.group.hits.map((hit) => {
			switch (hit.handleStatus) {
				case 'APPLIED':
					return t('aiProofreading.applied');
				case 'IGNORED':
					return t('aiProofreading.ignored');
				case 'MANUAL':
					return t('aiProofreading.manualAction');
				case 'AFFECTED':
					return t('aiProofreading.contentChanged');
				default:
					return '';
			}
		})
	);
	return Array.from(labels).filter(Boolean).join(' · ') || t('aiProofreading.processed');
});

const handleActivate = () => {
	if (props.mode === 'processed' || !currentHit.value) return;
	emit('activate', currentHit.value);
};
</script>

<template>
	<article
		:class="[
			'rounded-lg border bg-white px-4 py-3.5 transition-colors dark:bg-gray-900/40',
			mode === 'processed'
				? 'border-gray-100 opacity-70 dark:border-gray-800'
				: activeHitId && group.hits.some((hit) => hit.id === activeHitId)
				? 'border-blue-300 bg-blue-50/50 shadow-sm dark:border-blue-700 dark:bg-blue-950/20'
				: 'border-gray-200 hover:border-blue-200 dark:border-gray-700 dark:hover:border-blue-800',
		]"
		@click="handleActivate"
	>
		<div class="flex items-start justify-between gap-3">
			<div class="min-w-0">
				<p class="m-0 text-sm font-semibold text-gray-900 dark:text-gray-100">{{ group.title }}</p>
				<p class="mb-0 mt-1 line-clamp-2 text-xs leading-5 text-gray-500 dark:text-gray-400">{{ group.description }}</p>
			</div>
			<span
				v-if="mode === 'unlocated'"
				class="shrink-0 rounded border border-amber-200 bg-amber-50 px-2 py-0.5 text-xs text-amber-700 dark:border-amber-800 dark:bg-amber-950/30 dark:text-amber-300"
				>{{ t('aiProofreading.notLocated') }}</span
			>
			<span v-else-if="mode === 'processed'" class="shrink-0 text-xs text-gray-400">{{ processedStatusLabel }}</span>
		</div>

		<div class="mt-3 rounded-md bg-gray-50 px-3 py-2.5 dark:bg-gray-800/70">
			<p class="m-0 text-xs text-gray-400">{{ t('aiProofreading.sourceText') }}</p>
			<p class="mb-0 mt-1 break-words text-sm leading-6 text-gray-800 dark:text-gray-200">
				{{ group.text || t('aiProofreading.sourceExcerptUnavailable') }}
			</p>
		</div>

		<div class="mt-2 border-l-2 border-blue-400 pl-3">
			<p class="m-0 text-xs text-gray-400">{{ t('aiProofreading.suggestedChanges') }}</p>
			<p class="mb-0 mt-1 text-sm leading-6 text-blue-700 dark:text-blue-300">{{ suggestionText }}</p>
		</div>

		<div v-if="mode === 'pending'" class="mt-3 flex flex-wrap items-center gap-1.5" @click.stop>
			<template v-if="hasMultipleActionableHits">
				<el-button text size="small" :icon="ArrowLeft" :disabled="disabled" @click="emit('navigate', { hit: currentHit, step: -1 })">{{
					t('aiProofreading.previousOccurrence')
				}}</el-button>
				<el-button text size="small" :icon="ArrowRight" :disabled="disabled" @click="emit('navigate', { hit: currentHit, step: 1 })">{{
					t('aiProofreading.nextOccurrence')
				}}</el-button>
			</template>
			<div class="ml-auto flex items-center gap-1.5">
				<el-button text size="small" :disabled="disabled || !currentHit" @click="emit('ignore', currentHit)">{{
					t('aiProofreading.ignore')
				}}</el-button>
				<el-button v-if="canApplyAll" plain type="primary" size="small" :disabled="disabled" @click="emit('applyAll', group)">{{
					t('aiProofreading.applyAll')
				}}</el-button>
				<el-button type="primary" size="small" :disabled="disabled || !canApplyCurrent" @click="emit('applyCurrent', currentHit)">{{
					t('aiProofreading.apply')
				}}</el-button>
			</div>
		</div>

		<div v-else-if="mode === 'unlocated'" class="mt-3 flex flex-wrap justify-end gap-1.5" @click.stop>
			<el-button text size="small" :icon="CopyDocument" :disabled="disabled" @click="emit('copySuggestion', group)">{{
				t('aiProofreading.copySuggestion')
			}}</el-button>
			<el-button text size="small" :disabled="disabled || !currentHit" @click="emit('ignore', currentHit)">{{
				t('aiProofreading.ignore')
			}}</el-button>
			<el-button plain type="primary" size="small" :disabled="disabled || !currentHit" @click="emit('markManual', currentHit)">{{
				t('aiProofreading.markAsProcessed')
			}}</el-button>
		</div>
	</article>
</template>
