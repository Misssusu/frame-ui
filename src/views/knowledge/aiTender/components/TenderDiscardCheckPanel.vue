<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed } from 'vue';
import { CircleCheck, DocumentChecked, Files, List, Loading, Location, MagicStick, WarningFilled } from '@element-plus/icons-vue';
import type { AiTenderItem, AiTenderSeverity } from '/@/types/aiTender';

interface Props {
	items: AiTenderItem[];
	busy?: boolean;
	disabled?: boolean;
	checked?: boolean;
	progress?: number;
}

interface Emits {
	check: [];
}

interface SeverityPresentation {
	label: string;
	tagType: 'danger' | 'warning' | 'primary' | 'info';
}

const props = withDefaults(defineProps<Props>(), {
	busy: false,
	disabled: false,
	checked: false,
	progress: 0,
});
const emit = defineEmits<Emits>();

const checkScopes = [
	{
		get title() {
			return t('aiTender.disqualificationClauses');
		},
		get description() {
			return t('aiTender.checkDisqualificationAndMandatoryConditions');
		},
		icon: List,
	},
	{
		get title() {
			return t('aiTender.writtenText');
		},
		get description() {
			return t('aiTender.checkCommitmentsPricesSignaturesSealsAndParameterResponses');
		},
		icon: DocumentChecked,
	},
	{
		get title() {
			return t('aiTender.evidenceLocation');
		},
		get description() {
			return t('aiTender.reviewChaptersAndTenderSourceReferences');
		},
		icon: Location,
	},
	{
		get title() {
			return t('aiTender.missingMaterials');
		},
		get description() {
			return t('aiTender.identifyMissingEvidenceCertificatesAndAttachments');
		},
		icon: Files,
	},
] as const;
const severityPresentations: Record<Exclude<AiTenderSeverity, null>, SeverityPresentation> = {
	LOW: {
		get label() {
			return t('aiTender.lowRisk');
		},
		tagType: 'info',
	},
	MEDIUM: {
		get label() {
			return t('aiTender.mediumRisk');
		},
		tagType: 'primary',
	},
	HIGH: {
		get label() {
			return t('aiTender.highRisk');
		},
		tagType: 'warning',
	},
	CRITICAL: {
		get label() {
			return t('aiTender.criticalRisk');
		},
		tagType: 'danger',
	},
};
const riskItems = computed(() =>
	props.items
		.filter((item) => item.itemType === 'RISK')
		.slice()
		.sort((left, right) => severityWeight(right.severity) - severityWeight(left.severity) || left.sortOrder - right.sortOrder)
);
const presentedRiskItems = computed(() =>
	riskItems.value.map((item) => ({
		item,
		severity: severityPresentation(item.severity),
	}))
);
const criticalCount = computed(() => riskItems.value.filter((item) => item.severity === 'CRITICAL' || item.severity === 'HIGH').length);
const normalizedProgress = computed(() => Math.max(0, Math.min(100, Math.round(props.progress))));

function severityWeight(severity?: AiTenderSeverity): number {
	return (
		{
			CRITICAL: 4,
			HIGH: 3,
			MEDIUM: 2,
			LOW: 1,
		}[severity ?? 'LOW'] ?? 1
	);
}

function severityPresentation(severity?: AiTenderSeverity): SeverityPresentation {
	if (!severity)
		return {
			get label() {
				return t('aiTender.undetermined');
			},
			tagType: 'info',
		};
	return severityPresentations[severity];
}
</script>

<template>
	<section class="min-h-full bg-[var(--el-bg-color)]">
		<header class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[960px]:flex-wrap">
			<div class="flex min-w-0 flex-wrap items-center gap-2">
				<span
					v-if="busy"
					class="inline-flex items-center gap-1.5 rounded-full border border-[var(--el-color-primary-light-7)] bg-[var(--el-color-primary-light-9)] px-2.5 py-1 text-[11px] font-medium text-[var(--el-color-primary)]"
				>
					<el-icon class="is-loading"><Loading /></el-icon>{{ t('aiTender.disqualificationCheckInProgress') }}</span
				>
				<span
					v-else
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.riskIndicatorCount', { count: riskItems.length }) }}</span
				>
				<span
					v-if="!busy"
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.criticalRiskCount', { count: criticalCount }) }}</span
				>
			</div>
			<el-button size="small" type="primary" :icon="MagicStick" :loading="busy" :disabled="disabled" @click="emit('check')">
				{{ busy ? t('aiTender.checking') : checked || riskItems.length ? t('aiTender.checkAgain') : t('aiTender.startAiCheck') }}
			</el-button>
		</header>

		<div
			v-if="busy"
			class="mt-3 overflow-hidden rounded-[10px] border border-[var(--el-color-primary-light-7)] bg-[var(--el-bg-color)]"
			role="status"
			aria-live="polite"
			aria-busy="true"
		>
			<div class="border-b border-[var(--el-color-primary-light-8)] bg-[var(--el-color-primary-light-9)] px-5 py-4">
				<div class="flex items-start gap-3.5">
					<span
						class="grid h-10 w-10 shrink-0 place-items-center rounded-[9px] border border-[var(--el-color-primary-light-7)] bg-[var(--el-bg-color)] text-[var(--el-color-primary)]"
					>
						<el-icon class="is-loading" :size="20"><Loading /></el-icon>
					</span>
					<div class="min-w-0 flex-1">
						<div class="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
							<strong class="text-[15px] font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.checkingDisqualificationRisks') }}</strong>
							<span v-if="normalizedProgress" class="font-mono text-xs font-bold text-[var(--el-color-primary)]"> {{ normalizedProgress }}% </span>
						</div>
						<p class="mb-0 mt-1 text-xs leading-5 text-[var(--el-text-color-secondary)]">
							{{ t('aiTender.theSystemChecksCompletedBidTextAgainstTenderDisqualification') }}
						</p>
						<div v-if="normalizedProgress" class="mt-3">
							<el-progress :percentage="normalizedProgress" :show-text="false" :stroke-width="6" />
						</div>
						<p v-else class="mb-0 mt-2 text-[11px] text-[var(--el-text-color-secondary)]">
							{{ t('aiTender.taskSubmittedPreparingContentForChecking') }}
						</p>
					</div>
				</div>
			</div>
			<div class="grid grid-cols-4 divide-x divide-[var(--el-border-color-extra-light)] max-[1080px]:grid-cols-2 max-[1080px]:divide-x-0">
				<div v-for="scope in checkScopes" :key="scope.title" class="flex min-w-0 items-start gap-2.5 px-4 py-3.5">
					<el-icon class="mt-0.5 shrink-0 text-[var(--el-color-primary)]" :size="17">
						<component :is="scope.icon" />
					</el-icon>
					<div class="min-w-0">
						<strong class="block text-xs text-[var(--el-text-color-regular)]">{{ scope.title }}</strong>
						<span class="mt-0.5 block text-[11px] leading-5 text-[var(--el-text-color-secondary)]">{{ scope.description }}</span>
					</div>
				</div>
			</div>
			<div class="flex items-center gap-2.5 border-t border-[var(--el-border-color-extra-light)] bg-[var(--el-fill-color-extra-light)] px-4 py-2.5">
				<el-icon class="shrink-0 text-[var(--el-color-warning)]" :size="17"><WarningFilled /></el-icon>
				<p class="m-0 text-[11px] leading-5 text-[var(--el-text-color-secondary)]">
					{{ t('aiTender.resultsAreOnlyReviewIndicatorsAfterTheCheckReview') }}
				</p>
			</div>
		</div>

		<div
			v-else
			class="mt-3 flex items-center gap-2.5 rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-3.5 py-2.5"
			role="note"
		>
			<el-icon class="shrink-0 text-[var(--el-color-warning)]" :size="18"><WarningFilled /></el-icon>
			<div class="flex min-w-0 flex-wrap items-baseline gap-x-2 gap-y-0.5">
				<strong class="text-xs text-[var(--el-text-color-primary)]">{{ t('aiTender.reviewEachAiResultManually') }}</strong>
				<p class="m-0 text-[11px] leading-5 text-[var(--el-text-color-secondary)]">
					{{ t('aiTender.modelConclusionsAreReviewIndicatorsNotFinalDecisionsBy') }}
				</p>
			</div>
		</div>

		<div v-if="!busy && riskItems.length" class="mt-3 grid gap-3.5">
			<article
				v-for="({ item, severity }, index) in presentedRiskItems"
				:key="item.id"
				class="risk-result-card overflow-hidden rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]"
			>
				<header class="flex items-start justify-between gap-4 border-b border-[var(--el-border-color-extra-light)] px-4 py-3.5">
					<div class="flex min-w-0 items-start gap-[11px]">
						<span
							class="grid h-7 w-7 flex-none place-items-center rounded-md bg-[var(--el-fill-color-extra-light)] font-mono text-[10px] font-bold text-[var(--el-text-color-secondary)]"
							>{{ String(index + 1).padStart(2, '0') }}</span
						>
						<div>
							<h3 class="m-0 text-[15px] font-semibold text-[var(--el-text-color-primary)]">{{ item.title }}</h3>
							<p v-if="item.content" class="mb-0 mt-1 text-xs leading-5 text-[var(--el-text-color-secondary)]">{{ item.content }}</p>
						</div>
					</div>
					<el-tag :type="severity.tagType" size="small" effect="plain">
						{{ severity.label }}
					</el-tag>
				</header>

				<div
					class="grid grid-cols-[minmax(240px,1.2fr)_minmax(190px,.9fr)_minmax(190px,.9fr)] divide-x divide-[var(--el-border-color-extra-light)] max-[960px]:grid-cols-1 max-[960px]:divide-x-0 max-[960px]:divide-y"
				>
					<section class="p-3.5">
						<strong class="mb-2 block text-xs text-[var(--el-text-color-regular)]">{{ t('aiTender.evidenceAndLocation') }}</strong>
						<p v-if="item.sourceLocator" class="mb-2 mt-0 font-mono text-[10px] font-semibold text-[var(--el-color-primary)]">
							{{ item.sourceLocator }}
						</p>
						<pre class="m-0 whitespace-pre-wrap break-words font-sans text-xs leading-5 text-[var(--el-text-color-secondary)]">{{
							item.evidenceText || t('aiTender.noSourceExcerptReviewTheTenderDocumentManually')
						}}</pre>
					</section>
					<section class="p-3.5">
						<strong class="mb-2 block text-xs text-[var(--el-text-color-regular)]">{{ t('aiTender.riskReason') }}</strong>
						<p class="m-0 break-words text-xs leading-5 text-[var(--el-text-color-secondary)]">
							{{ item.reason || t('aiTender.aiDidNotProvideAClearReasonReviewThe') }}
						</p>
					</section>
					<section class="p-3.5">
						<strong class="mb-2 block text-xs text-[var(--el-text-color-regular)]">{{ t('aiTender.suggestedAction') }}</strong>
						<p class="m-0 break-words text-xs leading-5 text-[var(--el-text-color-secondary)]">
							{{ item.suggestion || t('aiTender.theBidOwnerMustConfirmWhoMakesCorrectionsAnd') }}
						</p>
					</section>
				</div>
			</article>
		</div>

		<div v-else-if="!busy" class="grid min-h-[300px] place-items-center content-center gap-2.5 text-center text-[var(--el-text-color-placeholder)]">
			<el-icon :size="34"><CircleCheck /></el-icon>
			<strong class="text-[var(--el-text-color-regular)]">{{
				checked ? t('aiTender.thisAiCheckFoundNoRiskIndicators') : t('aiTender.noDisqualificationRiskResults')
			}}</strong>
			<p class="m-0 max-w-[520px] text-[13px] leading-6">
				{{ checked ? t('aiTender.emptyResultsDoNotMeanZeroRiskReviewEach') : t('aiTender.reviewEachItemManuallyAfterTheAiCheckEmpty') }}
			</p>
		</div>
	</section>
</template>
