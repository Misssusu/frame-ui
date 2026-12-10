<template>
	<section
		class="overflow-hidden border rounded-lg border-red-200 bg-gradient-to-b from-red-50 to-white shadow-lg shadow-red-900/5 dark:border-red-900/80 dark:from-red-950/60 dark:to-gray-800/70 dark:shadow-black/25"
	>
		<div
			class="flex items-start gap-3 border-b border-red-100 bg-rose-50 dark:border-red-900/70 dark:bg-red-950/70"
			:class="compact ? 'px-3.5 py-3' : 'px-4 py-4'"
		>
			<div class="flex items-center justify-center text-white bg-red-600 rounded-lg size-9 shrink-0 shadow-lg shadow-red-600/20">
				<el-icon><WarningFilled /></el-icon>
			</div>
			<div class="flex-1 min-w-0">
				<div class="text-base font-bold leading-6 text-red-800 dark:text-red-200">{{ t('aiSkillsUi.securityCheckFailed') }}</div>
				<div class="mt-0.5 text-xs leading-4 text-red-900 dark:text-red-200">{{ t('aiSkillsUi.savingWasBlockedResolveTheRisksAndTryAgain') }}</div>
			</div>
			<el-tag class="mt-0.5 shrink-0" type="danger" effect="light">{{ t('aiSkillsUi.blocked') }}</el-tag>
		</div>

		<div class="pt-3.5" :class="compact ? 'px-3.5' : 'px-4'">
			<div class="flex items-center gap-1.5 mb-2 text-xs font-bold text-red-900 dark:text-red-200">
				<el-icon><Lock /></el-icon>
				<span>{{ t('aiSkillsUi.riskReason') }}</span>
			</div>
			<p class="m-0 text-base leading-6 break-words text-red-900 dark:text-red-200">
				{{ reason || t('aiSkillsUi.safetyRisksDetectedInTheSkillContent') }}
			</p>
		</div>

		<div v-if="matchedSegments.length" class="pt-3.5 pb-4" :class="compact ? 'px-3.5' : 'px-4'">
			<div class="flex items-center gap-1.5 mb-2 text-xs font-bold text-red-900 dark:text-red-200">
				<el-icon><DocumentChecked /></el-icon>
				<span>{{ t('aiSkillsUi.matchedContent') }}</span>
				<span
					class="inline-flex items-center justify-center h-5 px-1.5 font-bold rounded-full min-w-5 text-red-800 bg-red-100 dark:text-red-200 dark:bg-red-900/70"
				>
					{{ matchedSegments.length }}
				</span>
			</div>
			<ul class="grid gap-2 p-0 m-0 overflow-auto list-none" :class="compact ? 'max-h-28' : 'max-h-44'">
				<li
					v-for="(segment, index) in matchedSegments"
					:key="index"
					class="grid grid-cols-[24px_minmax(0,1fr)] gap-2 px-2.5 py-2 border rounded-md border-amber-200 bg-amber-50 text-amber-900 dark:border-amber-700/60 dark:bg-amber-950/50 dark:text-amber-200"
				>
					<span
						class="inline-flex items-center justify-center size-6 text-xs font-bold rounded-md text-amber-800 bg-amber-100 dark:text-amber-200 dark:bg-amber-800/60"
					>
						{{ index + 1 }}
					</span>
					<span class="min-w-0 font-mono text-xs leading-5 whitespace-pre-wrap break-words">{{ segment }}</span>
				</li>
			</ul>
		</div>
	</section>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { DocumentChecked, Lock, WarningFilled } from '@element-plus/icons-vue';

withDefaults(
	defineProps<{
		/** 风险原因 */
		reason: string;
		/** 命中的原文片段 */
		matchedSegments?: string[];
		/** 紧凑模式，用于抽屉 footer 等空间较小的位置 */
		compact?: boolean;
	}>(),
	{
		matchedSegments: () => [],
		compact: false,
	}
);
</script>
