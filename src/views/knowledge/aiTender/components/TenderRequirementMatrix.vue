<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, ref, shallowRef } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { Delete, MagicStick, Plus } from '@element-plus/icons-vue';
import type { AiTenderItem, AiTenderItemDraft, AiTenderSeverity } from '/@/types/aiTender';

type MatrixItemType = AiTenderItemDraft['itemType'];

interface Props {
	items: AiTenderItem[];
	saving?: boolean;
	busy?: boolean;
	disabled?: boolean;
}

interface Emits {
	save: [items: AiTenderItemDraft[]];
	generate: [];
	'dirty-change': [dirty: boolean];
}

interface EditableTenderItem extends Omit<AiTenderItemDraft, 'sourceLocator' | 'evidenceText' | 'maxScore'> {
	_clientKey: string;
	sourceLocator: string;
	evidenceText: string;
	maxScore?: number;
}

interface MatrixCategory {
	key: MatrixItemType;
	label: string;
	description: string;
}

const props = withDefaults(defineProps<Props>(), {
	saving: false,
	busy: false,
	disabled: false,
});
const emit = defineEmits<Emits>();

const MAX_ITEMS = 1_000;
const MAX_SCORE = 99_999_999.99;
const categories: MatrixCategory[] = [
	{
		key: 'REQUIREMENT',
		get label() {
			return t('aiTender.responseRequirements');
		},
		get description() {
			return t('aiTender.qualificationCommercialAndTechnicalResponses');
		},
	},
	{
		key: 'SCORE',
		get label() {
			return t('aiTender.scoringCriteria');
		},
		get description() {
			return t('aiTender.scoringItemsPointsAndEvidence');
		},
	},
	{
		key: 'DISQUALIFICATION',
		get label() {
			return t('aiTender.disqualificationClauses');
		},
		get description() {
			return t('aiTender.mandatoryConditionsThatMayInvalidateABid');
		},
	},
];
const severityOptions: Array<{ label: string; value: Exclude<AiTenderSeverity, null> }> = [
	{
		get label() {
			return t('aiTender.low');
		},
		value: 'LOW',
	},
	{
		get label() {
			return t('aiTender.medium');
		},
		value: 'MEDIUM',
	},
	{
		get label() {
			return t('aiTender.high');
		},
		value: 'HIGH',
	},
	{
		get label() {
			return t('aiTender.critical');
		},
		value: 'CRITICAL',
	},
];
const activeType = shallowRef<MatrixItemType>('REQUIREMENT');
const draftItems = ref<EditableTenderItem[]>([]);
const originalPayloadSignature = shallowRef('[]');
let localKeySequence = 0;

const normalizedSavePayload = computed(() => toSavePayload(draftItems.value));
const isDirty = computed(() => payloadSignature(normalizedSavePayload.value) !== originalPayloadSignature.value);
const categoryCounts = computed<Record<MatrixItemType, number>>(() => ({
	REQUIREMENT: draftItems.value.filter((item) => item.itemType === 'REQUIREMENT').length,
	SCORE: draftItems.value.filter((item) => item.itemType === 'SCORE').length,
	DISQUALIFICATION: draftItems.value.filter((item) => item.itemType === 'DISQUALIFICATION').length,
}));
const currentItems = computed(() => draftItems.value.filter((item) => item.itemType === activeType.value));
const activeCategoryDescription = computed(() => categories.find((category) => category.key === activeType.value)?.description ?? '');
const mandatoryCount = computed(() => draftItems.value.filter((item) => item.mandatory).length);
const scoreTotal = computed(() =>
	draftItems.value.filter((item) => item.itemType === 'SCORE').reduce((total, item) => total + Number(item.maxScore ?? 0), 0)
);
const hasIncompleteItem = computed(() => draftItems.value.some((item) => !item.title.trim() || !item.content.trim()));
const hasInvalidScore = computed(() =>
	draftItems.value.some(
		(item) =>
			item.itemType === 'SCORE' &&
			item.maxScore != null &&
			(!Number.isFinite(Number(item.maxScore)) || Number(item.maxScore) <= 0 || Number(item.maxScore) > MAX_SCORE)
	)
);
const hasNoItems = computed(() => draftItems.value.length === 0);
const reachedItemLimit = computed(() => draftItems.value.length >= MAX_ITEMS);
const controlsDisabled = computed(() => props.disabled || props.saving || props.busy);

watchImmediate(
	() => props.items,
	(items) => {
		const matrixItems = items.filter((item): item is AiTenderItem & { itemType: MatrixItemType } => item.itemType !== 'RISK');
		draftItems.value = matrixItems.map((item) => toEditableItem(item));
		originalPayloadSignature.value = payloadSignature(toSavePayload(matrixItems));
	},
	{ deep: true }
);

watchImmediate(isDirty, (dirty) => emit('dirty-change', dirty));

function toEditableItem(item: AiTenderItem & { itemType: MatrixItemType }): EditableTenderItem {
	return {
		_clientKey: item.id ? `item-${item.id}` : createLocalKey(),
		id: item.id,
		sourceId: item.sourceId ?? null,
		itemType: item.itemType,
		title: item.title ?? '',
		content: item.content ?? '',
		mandatory: Boolean(item.mandatory),
		maxScore: item.maxScore == null ? undefined : Number(item.maxScore),
		severity: item.severity ?? null,
		sourceLocator: item.sourceLocator ?? '',
		evidenceText: item.evidenceText ?? '',
		sortOrder: Number(item.sortOrder ?? 0),
	};
}

function createLocalKey(): string {
	localKeySequence += 1;
	return `new-item-${Date.now()}-${localKeySequence}`;
}

function addItem(): void {
	if (controlsDisabled.value || reachedItemLimit.value) return;
	const type = activeType.value;
	draftItems.value.push({
		_clientKey: createLocalKey(),
		itemType: type,
		title: '',
		content: '',
		mandatory: type !== 'SCORE',
		maxScore: type === 'SCORE' ? 1 : undefined,
		severity: type === 'DISQUALIFICATION' ? 'HIGH' : null,
		sourceLocator: '',
		evidenceText: '',
		sortOrder: draftItems.value.length,
	});
}

function removeItem(clientKey: string): void {
	draftItems.value = draftItems.value.filter((item) => item._clientKey !== clientKey);
}

function toSavePayload(items: readonly (AiTenderItemDraft | (AiTenderItem & { itemType: MatrixItemType }))[]): AiTenderItemDraft[] {
	return items.map((item, index) => ({
		id: item.id,
		sourceId: item.sourceId ?? null,
		itemType: item.itemType,
		title: item.title.trim(),
		content: item.content.trim(),
		mandatory: Boolean(item.mandatory),
		maxScore: item.itemType === 'SCORE' && item.maxScore != null ? Number(item.maxScore) : null,
		severity: item.severity ?? null,
		sourceLocator: item.sourceLocator?.trim() || null,
		evidenceText: item.evidenceText?.trim() || null,
		sortOrder: index,
	}));
}

function payloadSignature(payload: readonly AiTenderItemDraft[]): string {
	return JSON.stringify(payload);
}

function save(): void {
	if (controlsDisabled.value || hasIncompleteItem.value || hasInvalidScore.value || !isDirty.value) return;
	emit(
		'save',
		normalizedSavePayload.value.map((item) => ({ ...item }))
	);
}
</script>

<template>
	<section class="min-h-full bg-[var(--el-bg-color)]">
		<header class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[860px]:flex-wrap">
			<div class="flex min-w-0 flex-wrap items-center gap-2">
				<span
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.matrixItemCount', { count: draftItems.length }) }}</span
				>
				<span
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.mandatoryItemCount', { count: mandatoryCount }) }}</span
				>
				<span
					class="rounded-full border border-[color-mix(in_srgb,var(--el-color-primary)_24%,var(--el-border-color-lighter))] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-color-primary)]"
					>{{ t('aiTender.matrixScoreTotal', { score: scoreTotal }) }}</span
				>
			</div>
			<div class="flex shrink-0 gap-2 max-[860px]:w-full max-[860px]:flex-wrap">
				<el-button size="small" type="primary" plain :icon="MagicStick" :loading="busy" :disabled="disabled || saving" @click="emit('generate')">
					{{ draftItems.length ? t('aiTender.extractAgain') : t('aiTender.extractMatrixWithAi') }}
				</el-button>
				<el-button
					type="primary"
					size="small"
					:loading="saving"
					:disabled="disabled || busy || hasIncompleteItem || hasInvalidScore || hasNoItems || !isDirty"
					@click="save"
					>{{ t('aiTender.saveMatrix') }}</el-button
				>
			</div>
		</header>

		<el-tabs v-model="activeType" class="mt-1.5">
			<el-tab-pane v-for="category in categories" :key="category.key" :name="category.key">
				<template #label>
					<span class="inline-flex items-center gap-[7px]">
						{{ category.label }}
						<small
							class="min-w-5 rounded-full bg-[var(--el-fill-color)] px-1.5 py-px text-center font-mono text-[10px] text-[var(--el-text-color-secondary)]"
						>
							{{ categoryCounts[category.key] }}
						</small>
					</span>
				</template>
			</el-tab-pane>
		</el-tabs>

		<div class="mb-3 flex items-center justify-between gap-4">
			<p class="m-0 text-[13px] text-[var(--el-text-color-secondary)]">{{ activeCategoryDescription }}</p>
			<el-button :icon="Plus" type="primary" text :disabled="controlsDisabled || reachedItemLimit" @click="addItem">{{
				t('aiTender.addItem')
			}}</el-button>
		</div>

		<el-form class="matrix-form grid gap-3.5" :disabled="controlsDisabled" label-position="top" @submit.prevent>
			<article
				v-for="(item, index) in currentItems"
				:key="item._clientKey"
				class="overflow-hidden rounded-xl border border-l-[3px] border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-[18px] pb-[18px] pt-4"
				:class="item.itemType === 'DISQUALIFICATION' ? 'border-l-[var(--el-color-warning)]' : 'border-l-[var(--el-color-primary)]'"
			>
				<header class="mb-3.5 flex items-center justify-between gap-3">
					<div class="flex min-w-0 items-center gap-2.5">
						<span
							class="grid h-7 w-7 shrink-0 place-items-center rounded-[7px] font-mono text-[11px] font-bold"
							:class="
								item.itemType === 'DISQUALIFICATION'
									? 'bg-[color-mix(in_srgb,var(--el-color-warning)_13%,var(--el-fill-color-light))] text-[color-mix(in_srgb,var(--el-color-warning)_82%,var(--el-text-color-primary))]'
									: 'bg-[color-mix(in_srgb,var(--el-color-primary)_10%,var(--el-fill-color-light))] text-[var(--el-color-primary)]'
							"
						>
							{{ String(index + 1).padStart(2, '0') }}
						</span>
						<strong class="truncate text-sm text-[var(--el-text-color-primary)]">{{ item.title || t('aiTender.incompleteItems') }}</strong>
					</div>
					<el-button
						:icon="Delete"
						type="danger"
						text
						:disabled="controlsDisabled"
						:aria-label="t('aiTender.deleteThisItem')"
						@click="removeItem(item._clientKey)"
					/>
				</header>

				<div class="grid grid-cols-[minmax(0,1fr)_minmax(150px,220px)] gap-3.5 max-[860px]:grid-cols-1">
					<el-form-item class="!mb-3.5" :label="t('aiTender.itemTitle')" required>
						<el-input v-model="item.title" maxlength="200" show-word-limit :placeholder="t('aiTender.enterAVerifiableResponseItem')" />
					</el-form-item>
					<el-form-item v-if="item.itemType === 'SCORE'" class="!mb-3.5" :label="t('aiTender.maximumScore')">
						<el-input-number v-model="item.maxScore" :min="0.01" :max="MAX_SCORE" :step="0.01" :precision="2" controls-position="right" />
					</el-form-item>
					<el-form-item v-else-if="item.itemType === 'DISQUALIFICATION'" class="!mb-3.5" :label="t('aiTender.riskLevel')">
						<el-select v-model="item.severity" :placeholder="t('aiTender.selectARiskLevel')">
							<el-option v-for="option in severityOptions" :key="option.value" :label="option.label" :value="option.value" />
						</el-select>
					</el-form-item>
					<el-form-item v-else class="!mb-3.5" :label="t('aiTender.responseAttributes')">
						<el-switch v-model="item.mandatory" inline-prompt :active-text="t('aiTender.required')" :inactive-text="t('aiTender.general')" />
					</el-form-item>
				</div>

				<el-form-item class="!mb-3.5" :label="t('aiTender.detailedRequirements')" required>
					<el-input
						v-model="item.content"
						type="textarea"
						:rows="3"
						maxlength="3000"
						show-word-limit
						:placeholder="t('aiTender.recordTheCompleteRequirementsOrScoringRulesFromThe')"
					/>
				</el-form-item>

				<div
					class="rounded-[10px] border border-[color-mix(in_srgb,var(--el-color-primary)_20%,var(--el-border-color-lighter))] bg-[color-mix(in_srgb,var(--el-color-primary)_5%,var(--el-bg-color))] px-3.5 pb-0 pt-[13px]"
				>
					<div class="mb-2.5 flex items-baseline gap-2.5">
						<strong class="text-[13px] text-[var(--el-color-primary)]">{{ t('aiTender.sourceEvidence') }}</strong>
						<span class="text-[11px] text-[var(--el-text-color-secondary)]">{{ t('aiTender.retainedForManualReviewWhenSaved') }}</span>
					</div>
					<div class="grid grid-cols-[minmax(180px,0.7fr)_minmax(260px,1.3fr)] gap-3.5 max-[860px]:grid-cols-1">
						<el-form-item class="!mb-3.5" :label="t('aiTender.evidenceLocation')">
							<el-input v-model="item.sourceLocator" maxlength="255" :placeholder="t('aiTender.examplePage37EvaluationCriteria23')" />
						</el-form-item>
						<el-form-item class="!mb-3.5" :label="t('aiTender.sourceExcerpt')">
							<el-input
								v-model="item.evidenceText"
								type="textarea"
								:rows="2"
								maxlength="2000"
								:placeholder="t('aiTender.pasteTenderSourceTextThatSupportsThisConclusion')"
							/>
						</el-form-item>
					</div>
				</div>
			</article>

			<el-empty v-if="!currentItems.length" :image-size="72" :description="t('aiTender.noItemsInThisCategory')">
				<el-button :icon="Plus" type="primary" :disabled="controlsDisabled || reachedItemLimit" @click="addItem">{{
					t('aiTender.addFirstItem')
				}}</el-button>
			</el-empty>
		</el-form>

		<p v-if="hasIncompleteItem" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.completeEachItemTitleAndRequirementBeforeSaving') }}
		</p>
		<p v-else-if="hasInvalidScore" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.scoreRange', { max: MAX_SCORE }) }}
		</p>
		<p v-else-if="reachedItemLimit" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.matrixLimit', { max: MAX_ITEMS }) }}
		</p>
	</section>
</template>

<style scoped>
/* Element Plus 在 el-form-item 内部生成 label，模板无法为该 DOM 直接挂 utility class。 */
.matrix-form :deep(.el-form-item__label) {
	color: var(--el-text-color-regular);
	font-size: 12px;
}
</style>
