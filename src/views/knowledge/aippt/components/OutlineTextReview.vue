<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef, useTemplateRef } from 'vue';
import { ArrowDown, ArrowUp, CircleCheck, CircleClose, CopyDocument, Location, Refresh } from '@element-plus/icons-vue';
import type { AipptGenerateFormValue } from '/@/types/aippt';
import { analyzeOutlineText, type OutlineTextIssue } from '../core/outlineTextAnalysis';

interface Props {
	form: AipptGenerateFormValue;
	applying?: boolean;
}

interface Emits {
	apply: [];
	regenerate: [];
	copy: [];
	modifyRequirements: [];
}

const props = withDefaults(defineProps<Props>(), { applying: false });
const emit = defineEmits<Emits>();
const model = defineModel<string>({ required: true });
const textareaRef = useTemplateRef<HTMLTextAreaElement>('textarea');
const scrollTop = shallowRef(0);
const rulesCollapsed = shallowRef(false);
const lineHeight = 24;
const editorPadding = 16;
const analysis = computed(() => analyzeOutlineText(model.value));
const lines = computed(() => model.value.split(/\r?\n/u));
const styleLabel = computed(
	() =>
		({
			GENERAL: t('aippt.general2'),
			ACADEMIC: t('aippt.academic2'),
			WORKPLACE: t('aippt.workplace2'),
			EDUCATION: t('aippt.education2'),
			MARKETING: t('aippt.marketing2'),
		}[props.form.contentStyle])
);

function lineTop(line: number): string {
	return `${editorPadding + (line - 1) * lineHeight - scrollTop.value}px`;
}

function handleScroll(event: Event): void {
	scrollTop.value = (event.target as HTMLTextAreaElement).scrollTop;
}

function locateIssue(issue: OutlineTextIssue): void {
	const textarea = textareaRef.value;
	if (!textarea) return;
	const targetTop = Math.max(0, editorPadding + (issue.line - 2) * lineHeight);
	textarea.scrollTop = targetTop;
	scrollTop.value = targetTop;
	const offset = lines.value.slice(0, issue.line - 1).reduce((total, line) => total + line.length + 1, 0);
	textarea.focus();
	textarea.setSelectionRange(offset, offset + (lines.value[issue.line - 1]?.length ?? 0));
}
</script>

<template>
	<section class="outline-review">
		<header class="review-header">
			<div class="review-title-group">
				<div>
					<h2 class="review-title">{{ t('aippt.confirmOutlineText') }}</h2>
					<p class="review-subtitle">{{ t('aippt.reviewYourChangesBeforeApplyingThePresentationOutlineThe') }}</p>
				</div>
				<el-button text type="primary" @click="emit('modifyRequirements')">{{ t('aippt.editRequirements') }}</el-button>
			</div>
			<div class="request-summary" :aria-label="t('aippt.generationSettingsSummary')">
				<span class="summary-title">{{ form.title }}</span>
				<span>{{ form.language === 'zh-CN' ? t('aippt.simplifiedChinese') : 'English' }}</span>
				<span>{{ styleLabel }}</span>
				<span>{{ t('aippt.modelName', { name: form.modelName }) }}</span>
			</div>
		</header>

		<div class="validation-summary">{{ t('aippt.textGeneratedYouCanContinueEditing') }}</div>

		<div class="review-workspace">
			<div class="editor-panel">
				<div class="editor-shell">
					<div class="line-gutter" aria-hidden="true">
						<span v-for="(_, index) in lines" :key="index" :style="{ top: lineTop(index + 1) }">{{ index + 1 }}</span>
					</div>
					<div class="textarea-wrap">
						<div
							v-for="issue in analysis.issues"
							:key="`issue-${issue.line}-${issue.message}`"
							class="issue-line"
							:style="{ top: lineTop(issue.line) }"
						/>
						<textarea
							ref="textarea"
							v-model="model"
							class="outline-textarea"
							spellcheck="false"
							:aria-label="t('aippt.editableMarkdownOutline')"
							@scroll="handleScroll"
						/>
					</div>
				</div>
			</div>

			<aside class="rules-panel" :class="{ 'is-collapsed': rulesCollapsed }">
				<button class="rules-header" type="button" @click="rulesCollapsed = !rulesCollapsed">
					<span>{{ t('aippt.outlineValidationRules') }}</span>
					<el-icon><ArrowDown v-if="rulesCollapsed" /><ArrowUp v-else /></el-icon>
				</button>
				<div v-show="!rulesCollapsed" class="rules-content">
					<div v-for="rule in analysis.rules" :key="rule.id" class="rule-row">
						<el-icon :class="rule.passed ? 'rule-pass' : 'rule-fail'">
							<CircleCheck v-if="rule.passed" />
							<CircleClose v-else />
						</el-icon>
						<div>
							<p>{{ rule.label }}</p>
							<span>{{ rule.detail }}</span>
						</div>
					</div>
					<div v-if="analysis.issues.length" class="issues-block">
						<strong>{{ t('aippt.issueCount', { count: analysis.issues.length }) }}</strong>
						<div v-for="issue in analysis.issues" :key="`${issue.line}-${issue.message}`" class="issue-card">
							<div>
								<span>{{ t('aippt.lineNumber', { number: issue.line }) }}</span>
								<p>{{ issue.message }}</p>
							</div>
							<el-button :icon="Location" link type="primary" @click="locateIssue(issue)">{{ t('aippt.locate') }}</el-button>
						</div>
					</div>
					<p v-if="analysis.valid" class="rules-success">{{ t('aippt.allRulesPassedYouCanApplyThePresentationOutline') }}</p>
				</div>
			</aside>
		</div>

		<footer class="review-actions">
			<div class="secondary-actions">
				<el-button :icon="Refresh" @click="emit('regenerate')">{{ t('aippt.generateAgain') }}</el-button>
				<el-button :icon="CopyDocument" @click="emit('copy')">{{ t('aippt.copyText') }}</el-button>
			</div>
			<p :class="analysis.valid ? 'action-valid' : 'action-invalid'">
				{{
					analysis.valid
						? t('aippt.validationPassedApplyTheOutlineToSaveItAs')
						: t('aippt.thereAreIssuesCorrectThemBeforeApplyingTheOutline', { value0: Math.max(analysis.issues.length, 1) })
				}}
			</p>
			<el-button type="primary" size="large" :loading="applying" :disabled="!analysis.valid" @click="emit('apply')">{{
				t('aippt.applyAsPresentationOutline')
			}}</el-button>
		</footer>
	</section>
</template>

<style scoped>
.outline-review {
	display: flex;
	height: 100%;
	min-height: 0;
	flex-direction: column;
	background: var(--el-bg-color);
	border: 1px solid var(--el-border-color-lighter);
}
.review-header {
	display: grid;
	gap: 12px;
	padding: 16px 20px;
	border-bottom: 1px solid var(--el-border-color-lighter);
}
.review-title-group {
	display: flex;
	align-items: flex-start;
	justify-content: space-between;
	gap: 16px;
}
.review-title {
	margin: 0;
	color: var(--el-text-color-primary);
	font-size: 20px;
	font-weight: 600;
}
.review-subtitle {
	margin: 5px 0 0;
	color: var(--el-text-color-secondary);
	font-size: 13px;
}
.request-summary {
	display: flex;
	min-width: 0;
	flex-wrap: wrap;
	align-items: center;
	gap: 0;
	color: var(--el-text-color-regular);
	font-size: 13px;
}
.request-summary span {
	padding: 0 16px;
	border-left: 1px solid var(--el-border-color-lighter);
}
.request-summary span:first-child {
	padding-left: 0;
	border-left: 0;
}
.summary-title {
	max-width: 420px;
	overflow: hidden;
	color: var(--el-text-color-primary);
	text-overflow: ellipsis;
	white-space: nowrap;
}
.validation-summary {
	display: flex;
	align-items: center;
	justify-content: space-between;
	gap: 16px;
	padding: 10px 20px;
	border-bottom: 1px solid var(--el-border-color-lighter);
	color: var(--el-text-color-regular);
	font-size: 13px;
}
.summary-counts {
	display: flex;
	flex-wrap: wrap;
	align-items: center;
	justify-content: flex-end;
	gap: 18px;
}
.is-valid,
.action-valid {
	color: var(--el-color-success);
}
.is-invalid,
.action-invalid {
	color: var(--el-color-danger);
}
.review-workspace {
	display: grid;
	flex: 1;
	min-height: 0;
	grid-template-columns: minmax(0, 1fr) 320px;
}
.editor-panel {
	display: flex;
	min-width: 0;
	min-height: 0;
	flex-direction: column;
	border-right: 1px solid var(--el-border-color-lighter);
}
.fixed-pages-strip {
	display: flex;
	flex-wrap: wrap;
	align-items: center;
	gap: 18px;
	padding: 8px 16px;
	border-bottom: 1px solid var(--el-border-color-lighter);
	background: var(--el-fill-color-extra-light);
	color: var(--el-text-color-secondary);
	font-size: 12px;
}
.fixed-pages-label {
	color: var(--el-text-color-primary);
	font-weight: 600;
}
.editor-shell {
	display: grid;
	flex: 1;
	min-height: 0;
	grid-template-columns: 48px minmax(0, 1fr);
	overflow: hidden;
}
.page-rail {
	position: relative;
	overflow: hidden;
	border-right: 1px dashed var(--el-border-color);
	background: var(--el-fill-color-extra-light);
}
.page-marker {
	position: absolute;
	right: 10px;
	left: 10px;
	display: grid;
	gap: 1px;
	color: var(--el-color-primary);
	font-size: 12px;
	line-height: 18px;
}
.page-marker strong {
	font-weight: 600;
}
.page-marker span {
	color: var(--el-text-color-secondary);
	font-size: 11px;
}
.line-gutter {
	position: relative;
	overflow: hidden;
	background: var(--el-fill-color-extra-light);
	color: var(--el-text-color-placeholder);
	font-family: 'JetBrains Mono', 'SFMono-Regular', Consolas, monospace;
	font-size: 12px;
}
.line-gutter span {
	position: absolute;
	right: 13px;
	height: 24px;
	line-height: 24px;
}
.textarea-wrap {
	position: relative;
	min-width: 0;
	min-height: 0;
	overflow: hidden;
	background: var(--el-bg-color);
}
.outline-textarea {
	position: relative;
	z-index: 2;
	box-sizing: border-box;
	width: 100%;
	height: 100%;
	resize: none;
	border: 0;
	outline: none;
	background: transparent;
	padding: 16px 20px;
	color: var(--el-text-color-primary);
	font-family: 'JetBrains Mono', 'SFMono-Regular', Consolas, 'Microsoft YaHei', monospace;
	font-size: 14px;
	line-height: 24px;
	tab-size: 2;
	white-space: pre;
}
.page-divider {
	position: absolute;
	z-index: 1;
	right: 12px;
	left: 0;
	height: 0;
	border-top: 1px dashed var(--el-border-color);
	pointer-events: none;
}
.page-divider span {
	position: absolute;
	top: -10px;
	left: 8px;
	background: var(--el-bg-color);
	padding: 0 6px;
	color: var(--el-text-color-placeholder);
	font-size: 10px;
}
.issue-line {
	position: absolute;
	z-index: 0;
	right: 0;
	left: 0;
	height: 24px;
	border-left: 2px solid var(--el-color-danger);
	background: var(--el-color-danger-light-9);
	pointer-events: none;
}
.rules-panel {
	min-width: 0;
	min-height: 0;
	overflow: auto;
	background: var(--el-bg-color);
}
.rules-header {
	display: flex;
	width: 100%;
	align-items: center;
	justify-content: space-between;
	border: 0;
	border-bottom: 1px solid var(--el-border-color-lighter);
	background: transparent;
	padding: 14px 16px;
	color: var(--el-text-color-primary);
	font: inherit;
	font-weight: 600;
	cursor: pointer;
}
.rules-content {
	display: grid;
	gap: 0;
	padding: 4px 16px 16px;
}
.rule-row {
	display: grid;
	grid-template-columns: 18px minmax(0, 1fr);
	gap: 9px;
	padding: 12px 0;
	border-bottom: 1px solid var(--el-border-color-extra-light);
}
.rule-row p,
.issue-card p {
	margin: 0;
	color: var(--el-text-color-regular);
	font-size: 12px;
	line-height: 1.55;
}
.rule-row span {
	display: block;
	margin-top: 3px;
	color: var(--el-text-color-secondary);
	font-size: 11px;
}
.rule-pass {
	color: var(--el-color-success);
}
.rule-fail {
	color: var(--el-color-danger);
}
.issues-block {
	display: grid;
	gap: 10px;
	padding-top: 16px;
}
.issues-block > strong {
	color: var(--el-text-color-primary);
	font-size: 13px;
}
.issue-card {
	display: flex;
	align-items: flex-start;
	justify-content: space-between;
	gap: 8px;
	border: 1px solid var(--el-color-danger-light-7);
	background: var(--el-color-danger-light-9);
	padding: 10px;
}
.issue-card span {
	color: var(--el-color-danger);
	font-size: 11px;
}
.issue-card p {
	margin-top: 3px;
}
.rules-success {
	margin: 14px 0 0;
	color: var(--el-color-success);
	font-size: 12px;
}
.review-actions {
	display: grid;
	grid-template-columns: auto minmax(240px, 1fr) auto;
	align-items: center;
	gap: 20px;
	padding: 12px 16px;
	border-top: 1px solid var(--el-border-color-lighter);
	background: var(--el-bg-color);
}
.secondary-actions {
	display: flex;
	gap: 8px;
}
.review-actions p {
	margin: 0;
	text-align: center;
	font-size: 12px;
}
@media (max-width: 1100px) {
	.review-workspace {
		grid-template-columns: minmax(0, 1fr);
		overflow: auto;
	}
	.editor-panel {
		min-height: 560px;
		border-right: 0;
	}
	.rules-panel {
		border-top: 1px solid var(--el-border-color-lighter);
	}
	.review-actions {
		grid-template-columns: 1fr;
	}
	.review-actions p {
		order: -1;
		text-align: left;
	}
}
</style>
