<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed } from 'vue';
import { DocumentChecked, MagicStick, Refresh } from '@element-plus/icons-vue';
import type { AiTenderRun, AiTenderSource } from '/@/types/aiTender';

interface Props {
	content?: string | null;
	source: AiTenderSource | null;
	run?: AiTenderRun | null;
	busy?: boolean;
	readonly?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
	content: '',
	run: null,
	busy: false,
	readonly: false,
});
const emit = defineEmits<{ generate: [] }>();

const hasContent = computed(() => Boolean(props.content?.trim()));
const actionLabel = computed(() => (hasContent.value ? t('aiTender.analyzeAgain') : t('aiTender.startAiAnalysis')));
const formattedContent = computed(() => {
	const content = props.content?.trim() ?? '';
	if (!content.startsWith('{') && !content.startsWith('[')) return content;
	try {
		const parsed = JSON.parse(content) as Record<string, unknown>;
		const sections: Array<[string, unknown]> = [
			[t('aiTender.projectOverview'), parsed.projectOverview],
			[t('aiTender.keyDates'), parsed.keyDates],
			[t('aiTender.qualificationRequirements'), parsed.qualifications],
			[t('aiTender.deliveryScope'), parsed.deliveryScope],
			[t('aiTender.responseStrategy'), parsed.responseStrategy],
		];
		if (sections.some(([, value]) => value != null)) {
			return sections
				.filter(([, value]) => value != null)
				.map(([label, value]) => {
					const lines = Array.isArray(value) ? value.map((item) => `- ${String(item)}`).join('\n') : String(value);
					return `${label}\n${lines}`;
				})
				.join('\n\n');
		}
		return JSON.stringify(parsed, null, 2);
	} catch {
		return content;
	}
});
</script>

<template>
	<section class="min-h-full bg-[var(--el-bg-color)]">
		<header class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[700px]:flex-wrap">
			<div class="flex min-w-0 items-center gap-2 text-xs">
				<el-tag :type="hasContent ? 'success' : 'info'" size="small" effect="light">{{
					hasContent ? t('aiTender.analysisComplete') : t('aiTender.awaitingAnalysis')
				}}</el-tag>
				<span v-if="source" class="truncate text-[var(--el-text-color-secondary)]" :title="source.fileName">{{ source.fileName }}</span>
			</div>
			<el-button
				v-if="!readonly"
				type="primary"
				size="small"
				:icon="hasContent ? Refresh : MagicStick"
				:loading="busy"
				:disabled="!source"
				@click="emit('generate')"
			>
				{{ actionLabel }}
			</el-button>
		</header>

		<div
			v-if="run && (run.status === 'PENDING' || run.status === 'RUNNING')"
			class="mt-3 rounded-[10px] border border-[var(--el-color-primary-light-7)] bg-[var(--el-color-primary-light-9)] px-3.5 py-3 text-[13px] text-[var(--el-text-color-regular)]"
			aria-live="polite"
		>
			<div class="flex items-center justify-between gap-4">
				<span>{{ t('aiTender.analyzingKeyTenderFacts') }}</span>
				<strong>{{ run.progress }}%</strong>
			</div>
			<el-progress :percentage="run.progress" :show-text="false" :stroke-width="6" />
		</div>

		<div v-if="hasContent" class="mt-3 border-l-[3px] border-[var(--el-color-primary)] bg-[var(--el-fill-color-lighter)] px-[22px] py-5">
			<pre class="m-0 whitespace-pre-wrap break-words font-sans text-sm leading-7 text-[var(--el-text-color-primary)]">{{ formattedContent }}</pre>
		</div>
		<div v-else class="grid min-h-[280px] place-items-center content-center gap-2.5 text-center text-[var(--el-text-color-placeholder)]">
			<el-icon :size="30"><DocumentChecked /></el-icon>
			<strong class="text-[var(--el-text-color-regular)]">{{
				source ? t('aiTender.awaitingAnalysis2') : t('aiTender.uploadATenderDocumentFirst')
			}}</strong>
			<p class="m-0 text-[13px]">
				{{ source ? t('aiTender.keyFactsAndResponseSuggestionsAppearHereAfterAi') : t('aiTender.afterUploadTheSystemSavesASourceSnapshotBefore') }}
			</p>
		</div>

		<el-collapse v-if="source?.parsedContent" class="mt-3">
			<el-collapse-item :title="t('aiTender.viewParsedSourceReadOnly')" name="source">
				<el-input :model-value="source.parsedContent" type="textarea" :rows="14" readonly resize="vertical" />
			</el-collapse-item>
		</el-collapse>
	</section>
</template>
