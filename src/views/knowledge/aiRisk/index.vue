<template>
	<div v-loading="loading" class="risk-page layout-padding">
		<div v-if="loadError" class="load-error" role="alert">
			<p>{{ loadError }}</p>
			<el-button @click="loadConfig">{{ t('aiRiskUi.reload') }}</el-button>
		</div>
		<main v-if="ready" class="app-main layout-padding-auto layout-padding-view">
			<header class="page-header">
				<div class="header-settings">
					<h1>{{ t('aiRiskUi.chatRiskControl') }}</h1>
					<span class="master-divider"></span>
					<label for="risk-master">{{ t('aiRiskUi.mainSwitch') }}</label>
					<el-tooltip
						:content="
							config.enabled ? t('aiRiskUi.disablingPausesSensitiveWordAndCallCountChecks') : t('aiRiskUi.riskControlIsPausedAllRequestsAreAllowed')
						"
					>
						<el-switch id="risk-master" v-model="config.enabled" :disabled="!canEdit || saving" :aria-label="t('aiRiskUi.riskControlSwitch')" />
					</el-tooltip>
					<span class="tenant-caption">{{ t('aiRiskUi.currentTenant') }}</span>
				</div>
				<div class="header-actions">
					<span v-if="dirty" class="save-state">{{ t('aiRiskUi.unsavedChanges') }}</span
					><span v-else class="save-state">{{
						config.version ? t('aiRiskUi.savedVersion', { version: config.version }) : t('aiRiskUi.notSavedUsingApplicationDefaults')
					}}</span>
					<el-button v-if="dirty" text :disabled="saving" @click="resetDraft">{{ t('aiRiskUi.discardChanges') }}</el-button>
					<el-button :disabled="saving" @click="previewOpen = true">{{ t('aiRiskUi.preview') }}</el-button>
					<el-button v-if="canEdit" type="primary" :loading="saving" @click="saveConfig">{{ t('aiRiskUi.saveConfiguration') }}</el-button>
				</div>
			</header>
			<div v-if="saveError" class="save-error" role="alert">
				{{ saveError }} <el-button text @click="reloadConfig">{{ t('aiRiskUi.reloadConfiguration') }}</el-button>
			</div>

			<div class="workspace">
				<div class="flow-workspace">
					<RiskGraph
						:selected="selected"
						:enabled="config.enabled"
						:sensitive-enabled="config.sensitiveWord"
						:dark="dark"
						:trace="result?.path ?? []"
						:blocked-node="result && !result.allowed ? result.path[result.path.length - 1] : undefined"
						@select="selectNode"
					/>
				</div>

				<el-drawer v-model="inspectorOpen" :title="panelTitle" size="min(460px, 100vw)" class="inspector" destroy-on-close @closed="selected = null">
					<div class="panel-intro">
						<p class="panel-description">{{ panelDescription }}</p>
						<router-link v-if="selected === 'sensitive'" to="/admin/sensitive/index" class="maintenance-link" @click="inspectorOpen = false">
							{{ t('aiRiskUi.manageSensitiveWords') }}<el-icon><ArrowRight /></el-icon>
						</router-link>
					</div>
					<div class="inspector-body">
						<el-form label-position="top" :disabled="!canEdit || saving" @submit.prevent>
							<template v-if="selected === 'user' || selected === 'ip' || selected === 'source'">
								<el-form-item :label="t('aiRiskUi.callCountThreshold')" for="risk-times" :error="errors.times">
									<div class="input-with-unit">
										<el-input-number
											:key="thresholdInputVersion"
											@blur="thresholdInputVersion++"
											id="risk-times"
											v-model="config.times"
											:min="1"
											:max="100000"
											:precision="0"
											:aria-label="t('aiRiskUi.callCountThreshold')"
										/><span>{{ t('aiRiskUi.calls') }}</span>
									</div>
									<p class="field-help">{{ t('aiRiskUi.usersAndIpAddressesShareThisThreshold') }}</p>
								</el-form-item>
								<el-form-item :label="t('aiRiskUi.countingWindow')"
									><div class="readonly-field">{{ t('aiRiskUi.last24Hours') }}</div></el-form-item
								>
								<el-form-item :label="t('aiRiskUi.limitExceededMessage')" for="risk-error" :error="errors.errorMsg"
									><el-input
										id="risk-error"
										v-model="config.errorMsg"
										type="textarea"
										:rows="3"
										:maxlength="200"
										show-word-limit
										resize="none"
										:aria-label="t('aiRiskUi.limitExceededMessage')"
								/></el-form-item>
								<div class="context-note">
									<el-icon><InfoFilled /></el-icon><span>{{ t('aiRiskUi.usersOnTheAllowlistSkipAllChatRiskChecks') }}</span>
								</div>
							</template>

							<template v-else-if="selected === 'sensitive'">
								<el-form-item :label="t('aiRiskUi.defaultSensitiveWordCheck')"
									><el-switch v-model="config.sensitiveWord" :aria-label="t('aiRiskUi.defaultSensitiveWordCheck')" /><span class="switch-caption">{{
										config.sensitiveWord ? t('aiRiskUi.enabled') : t('aiRiskUi.disabled')
									}}</span></el-form-item
								>
								<el-form-item :label="t('aiRiskUi.blockMessage')" for="risk-sensitive-message" :error="errors.sensitiveMsg"
									><el-input
										id="risk-sensitive-message"
										v-model="config.sensitiveMsg"
										type="textarea"
										:rows="3"
										:maxlength="200"
										show-word-limit
										resize="none"
										:aria-label="t('aiRiskUi.sensitiveWordBlockMessage')"
								/></el-form-item>
								<div class="context-note">
									<el-icon><InfoFilled /></el-icon><span>{{ t('aiRiskUi.configureDefaultsForThisTenantHereKnowledgeBaseChats') }}</span>
								</div>
								<p class="detail-copy">{{ t('aiRiskUi.disablingTheMainSwitchAlsoPausesSensitiveWordChecks') }}</p>
							</template>

							<template v-else-if="selected === 'whitelist'">
								<RiskWhitelist v-model="config.whitelist" :disabled="!canEdit || saving" />
								<el-form-item v-if="config.noLimitUsernames.length" :label="t('aiRiskUi.existingUsernameAllowlist')">
									<div class="legacy-users">
										<el-tag
											v-for="name in config.noLimitUsernames"
											:key="name"
											:closable="canEdit && !saving"
											@close="config.noLimitUsernames = config.noLimitUsernames.filter((item) => item !== name)"
											>{{ name }}</el-tag
										>
									</div>
									<p class="field-help">{{ t('aiRiskUi.existingEntriesRemainAndCanBeRemovedAddNew') }}</p>
								</el-form-item>
								<div class="context-note">
									<el-icon><InfoFilled /></el-icon><span>{{ t('aiRiskUi.usersOnTheAllowlistSkipAllChatRiskChecks') }}</span>
								</div>
								<div class="explanation-row">
									<span>{{ t('aiRiskUi.allowlistMatch') }}</span
									><strong>{{ t('aiRiskUi.allowDirectly') }}</strong>
								</div>
								<div class="explanation-row">
									<span>{{ t('aiRiskUi.noMatch') }}</span
									><strong>{{ t('aiRiskUi.continueSensitiveWordAndCallCountChecks') }}</strong>
								</div>
							</template>
						</el-form>
					</div>
					<template #footer>
						<span v-if="dirty" class="drawer-save-state">{{ t('aiRiskUi.changesAreNotSaved') }}</span>
						<el-button @click="inspectorOpen = false">{{ t('aiRiskUi.returnToCanvas') }}</el-button>
						<el-button v-if="canEdit" type="primary" :loading="saving" @click="saveConfig">{{ t('aiRiskUi.saveConfiguration') }}</el-button>
					</template>
				</el-drawer>
			</div>
		</main>

		<el-dialog
			v-model="previewOpen"
			:title="t('aiRiskUi.rulePreview')"
			width="580px"
			class="risk-preview"
			:close-on-click-modal="false"
			destroy-on-close
		>
			<p class="preview-intro">{{ t('aiRiskUi.simulateARequestWithTheCurrentFormThisDoes') }}</p>
			<el-form label-position="top" :disabled="previewing" @submit.prevent="runPreview">
				<el-form-item :label="t('aiRiskUi.callSource')"
					><el-radio-group v-model="previewInput.source" :aria-label="t('aiRiskUi.callSource')"
						><el-radio-button value="internal">{{ t('aiRiskUi.internalUser') }}</el-radio-button
						><el-radio-button value="external">{{ t('aiRiskUi.externalAnonymousAccess') }}</el-radio-button></el-radio-group
					></el-form-item
				>
				<el-form-item v-if="previewInput.source === 'internal'" :label="t('aiRiskUi.previewUser')" :error="previewErrors.userId">
					<OrgSelector v-model="previewUsers" type="user" :multiple="false" :disabled="previewing" />
				</el-form-item>
				<el-form-item
					:label="previewInput.source === 'internal' ? t('aiRiskUi.userCallsInTheLast24Hours') : t('aiRiskUi.ipCallsInTheLast24Hours')"
					for="preview-count"
					:error="previewErrors.count"
					><el-input-number
						:key="previewInputVersion"
						@blur="previewInputVersion++"
						id="preview-count"
						v-model="previewInput.count"
						:min="0"
						:max="1000000"
						:precision="0"
						:aria-label="t('aiRiskUi.callCount')"
					/>
					<p class="field-help">{{ t('aiRiskUi.theExistingBoundaryAppliesBlockWhenTheCallCount') }}</p></el-form-item
				>
				<el-form-item :label="t('aiRiskUi.simulateASensitiveWordMatch')"
					><el-switch v-model="previewInput.sensitiveHit" :aria-label="t('aiRiskUi.simulatedSensitiveWordMatch')"
				/></el-form-item>
			</el-form>
			<div v-if="result" class="preview-result" :class="result.allowed ? 'result-allowed' : 'result-blocked'" role="status" aria-live="polite">
				<div class="result-heading">
					<el-icon><component :is="result.allowed ? CircleCheckFilled : CircleCloseFilled" /></el-icon
					><strong>{{ result.allowed ? t('aiRiskUi.allowCall') : t('aiRiskUi.blocked') }}</strong>
				</div>
				<p v-if="!result.allowed" class="result-message">{{ result.message }}</p>
				<p>{{ result.reason }}</p>
				<div class="result-path">
					<span v-for="(id, index) in result.path" :key="id" class="path-step"
						><el-icon v-if="index"><ArrowRight /></el-icon><span>{{ nodeLabels[id] }}</span></span
					>
				</div>
			</div>
			<template #footer
				><el-button @click="previewOpen = false">{{ t('aiRiskUi.returnToCanvas') }}</el-button
				><el-button type="primary" :loading="previewing" @click="runPreview">{{ t('aiRiskUi.runPreview') }}</el-button></template
			>
		</el-dialog>
	</div>
</template>

<script setup lang="ts" name="AiChatRisk">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, reactive, ref, watch, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ArrowRight, InfoFilled, CircleCheckFilled, CircleCloseFilled } from '@element-plus/icons-vue';
import RiskGraph from './RiskGraph.vue';
import RiskWhitelist from './RiskWhitelist.vue';
import OrgSelector from '/@/components/OrgSelector/index.vue';
import type { OrgItem } from '/@/components/OrgSelector/types';
import { getChatRiskConfig, saveChatRiskConfig, previewChatRisk } from '/@/api/knowledge/aiRisk';
import type { ChatRiskConfig, RiskNodeId, ChatRiskPreviewResult } from '/@/types/knowledge/chatRisk';
import { useThemeConfig } from '/@/stores/themeConfig';
import { auth } from '/@/utils/authFunction';

const canEdit = computed(() => auth('knowledge_aiRisk_edit'));
const theme = useThemeConfig();
const dark = computed(() => theme.themeConfig.isDark);
const loading = ref(false);
const ready = ref(false);
const saving = ref(false);
const previewing = ref(false);
const loadError = ref('');
const saveError = ref('');
const config = reactive<ChatRiskConfig>({
	tenantId: '',
	version: 0,
	enabled: false,
	times: 20,
	errorMsg: '',
	sensitiveWord: false,
	sensitiveMsg: '',
	noLimitUsernames: [],
	whitelist: [],
});
const cloneConfig = (value: ChatRiskConfig): ChatRiskConfig => JSON.parse(JSON.stringify(value));
const savedConfig = ref(cloneConfig(config));
const dirty = computed(() => JSON.stringify(config) !== JSON.stringify(savedConfig.value));
const nodeLabels: Record<RiskNodeId, string> = {
	get request() {
		return t('aiRiskUi.incomingRequest');
	},
	get whitelist() {
		return t('aiRiskUi.allowlistCheck');
	},
	get sensitive() {
		return t('aiRiskUi.sensitiveWordCheck');
	},
	get source() {
		return t('aiRiskUi.internalOrExternal');
	},
	get user() {
		return t('aiRiskUi.userCount');
	},
	get ip() {
		return t('aiRiskUi.ipCount');
	},
	get allow() {
		return t('aiRiskUi.allowCall');
	},
};
const titles = computed(() => ({
	...nodeLabels,
	get user() {
		return t('aiRiskUi.callCountThresholdConfiguration');
	},
	get ip() {
		return t('aiRiskUi.callCountThresholdConfiguration');
	},
	get source() {
		return t('aiRiskUi.callCountThresholdConfiguration');
	},
	get whitelist() {
		return t('aiRiskUi.riskControlAllowlist');
	},
}));
const descriptions: Record<RiskNodeId, string> = {
	get request() {
		return t('aiRiskUi.commonEntryForChatRequestChecks');
	},
	get sensitive() {
		return t('aiRiskUi.checkSensitiveContentFromUsersOutsideTheAllowlist');
	},
	get whitelist() {
		return t('aiRiskUi.setExemptionsByPersonDepartmentPositionOrRole');
	},
	get source() {
		return t('aiRiskUi.checkInternalUsersByUserAndExternalRequestsBy');
	},
	get user() {
		return t('aiRiskUi.checkInternalCallsByUser');
	},
	get ip() {
		return t('aiRiskUi.checkExternalCallsByIp');
	},
	get allow() {
		return t('aiRiskUi.allApplicableChecksPassed');
	},
};
const selected = ref<RiskNodeId | null>(null);
const inspectorOpen = ref(false);
watch(selected, (node) => {
	if (node) inspectorOpen.value = true;
});
const panelTitle = computed(() => (selected.value ? titles.value[selected.value] : t('aiRiskUi.nodeConfiguration')));
const panelDescription = computed(() => (selected.value ? descriptions[selected.value] : ''));
const thresholdInputVersion = ref(0);
const previewInputVersion = ref(0);
const errors = reactive({ times: '', errorMsg: '', sensitiveMsg: '' });
const previewOpen = ref(false);
const previewUsers = ref<OrgItem[]>([]);
const previewInput = reactive({ source: 'internal' as 'internal' | 'external', count: 12, sensitiveHit: false });
const previewErrors = reactive({ userId: '', count: '' });
const result = ref<ChatRiskPreviewResult>();

function selectNode(node: RiskNodeId) {
	if (node === 'request' || node === 'allow') {
		previewOpen.value = true;
		return;
	}
	selected.value = node;
}

function errorText(error: unknown, fallback: string) {
	const value = error as { msg?: string; message?: string; response?: { data?: { msg?: string; detail?: string } } };
	return value?.response?.data?.msg || value?.response?.data?.detail || value?.msg || value?.message || fallback;
}

async function loadConfig() {
	loading.value = true;
	loadError.value = '';
	try {
		const { data } = await getChatRiskConfig();
		Object.assign(config, cloneConfig(data));
		savedConfig.value = cloneConfig(data);
		ready.value = true;
		saveError.value = '';
		result.value = undefined;
	} catch (error) {
		loadError.value = errorText(error, t('aiRiskUi.failedToReadConfigurationTryAgain'));
	} finally {
		loading.value = false;
	}
}

async function reloadConfig() {
	if (dirty.value) {
		try {
			await ElMessageBox.confirm(t('aiRiskUi.reloadingDiscardsUnsavedChanges'), t('aiRiskUi.reloadConfiguration'), { type: 'warning' });
		} catch {
			return;
		}
	}
	await loadConfig();
}

function validateConfig() {
	errors.times = Number.isInteger(config.times) && config.times >= 1 && config.times <= 100000 ? '' : t('aiRiskUi.enterAnIntegerFrom1To100000');
	errors.errorMsg = config.errorMsg.trim() ? '' : t('aiRiskUi.enterALimitExceededMessage');
	errors.sensitiveMsg = config.sensitiveMsg.trim() ? '' : t('aiRiskUi.enterASensitiveWordBlockMessage');
	if (errors.times || errors.errorMsg) selected.value = 'user';
	else if (errors.sensitiveMsg) selected.value = 'sensitive';
	return !Object.values(errors).some(Boolean);
}

async function saveConfig() {
	if (!canEdit.value || saving.value || !ready.value) return;
	if (!validateConfig()) {
		ElMessage.warning(t('aiRiskUi.completeTheConfigurationBeforeSaving'));
		return;
	}
	saving.value = true;
	saveError.value = '';
	try {
		const { data } = await saveChatRiskConfig(cloneConfig(config));
		Object.assign(config, cloneConfig(data));
		savedConfig.value = cloneConfig(data);
		ElMessage.success(t('aiRiskUi.configurationSavedNewChatRequestsUseThisConfiguration'));
	} catch (error) {
		saveError.value = errorText(error, t('aiRiskUi.failedToSaveYourChangesAreRetained'));
	} finally {
		saving.value = false;
	}
}

function resetDraft() {
	Object.assign(config, cloneConfig(savedConfig.value));
	Object.assign(errors, { times: '', errorMsg: '', sensitiveMsg: '' });
	saveError.value = '';
}

watch(
	[config, previewInput, previewUsers],
	() => {
		result.value = undefined;
		Object.assign(errors, { times: '', errorMsg: '', sensitiveMsg: '' });
		Object.assign(previewErrors, { userId: '', count: '' });
	},
	{ deep: true }
);

async function runPreview() {
	if (previewing.value) return;
	if (!validateConfig()) {
		previewOpen.value = false;
		ElMessage.warning(t('aiRiskUi.completeTheCurrentConfigurationFirst'));
		return;
	}
	previewErrors.userId = previewInput.source === 'internal' && previewUsers.value[0]?.type !== 'user' ? t('aiRiskUi.selectASpecificPerson') : '';
	previewErrors.count =
		Number.isInteger(previewInput.count) && previewInput.count >= 0 && previewInput.count <= 1000000
			? ''
			: t('aiRiskUi.enterAValidNonNegativeInteger');
	if (Object.values(previewErrors).some(Boolean)) return;
	previewing.value = true;
	result.value = undefined;
	const snapshot = JSON.stringify([config, previewInput, previewUsers.value]);
	try {
		const { data } = await previewChatRisk({
			config: cloneConfig(config),
			...previewInput,
			userId: previewInput.source === 'internal' ? String(previewUsers.value[0].id) : undefined,
		});
		if (snapshot === JSON.stringify([config, previewInput, previewUsers.value])) result.value = data;
	} catch (error) {
		ElMessage.error(errorText(error, t('aiRiskUi.previewFailedTryAgain')));
	} finally {
		previewing.value = false;
	}
}

onMounted(loadConfig);
</script>

<style scoped lang="scss">
.risk-page {
	--risk-surface: #fff;
	--risk-sidebar: #f6f9fd;
	--risk-canvas: #f6faff;
	--risk-dot: #d5e2f3;
	--risk-text: #14213d;
	--risk-muted: #7b8ba6;
	--risk-border: #e6edf5;
	--risk-node-border: #b7cfff;
	--risk-selected: #f0f6ff;
	--risk-success-bg: #effbf6;
	--risk-input-border: #d5dfed;
	--el-border-radius-base: 6px;
	--el-font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
}
html.dark .risk-page {
	--risk-surface: #1e2732;
	--risk-sidebar: #15202b;
	--risk-canvas: #172330;
	--risk-dot: #304052;
	--risk-text: #e7e9ea;
	--risk-muted: #9babc0;
	--risk-border: #38444d;
	--risk-node-border: #485f7c;
	--risk-selected: #233954;
	--risk-success-bg: #183c34;
	--risk-input-border: #485363;
}
.risk-page {
	display: flex;
	color: var(--risk-text);
	font-size: 14px;
}
.app-main {
	min-height: 0;
	display: flex;
	flex-direction: column;
	min-width: 0;
	flex: 1;
}
.page-header {
	min-height: 60px;
	box-sizing: border-box;
	display: flex;
	align-items: center;
	justify-content: space-between;
	padding: 12px 20px;
	gap: 16px;
	border-bottom: 1px solid var(--risk-border);
}
.page-header h1 {
	font-size: 18px;
	line-height: 1.4;
	margin: 0;
	font-weight: 600;
}
.header-settings,
.header-actions {
	display: flex;
	align-items: center;
	gap: 12px;
	white-space: nowrap;
}
.header-settings label {
	font-size: 14px;
}
.header-actions .el-button {
	margin: 0;
}
.tenant-caption,
.save-state,
.drawer-save-state {
	color: var(--el-text-color-secondary);
	font-size: 12px;
}
.drawer-save-state {
	margin-right: 12px;
}
.master-divider {
	width: 1px;
	height: 20px;
	background: var(--el-border-color);
	margin: 0 4px;
}
.workspace {
	flex: 1;
	display: flex;
	min-height: 0;
}
.flow-workspace {
	flex: 1;
	min-width: 0;
	display: flex;
	flex-direction: column;
}
.panel-intro {
	display: flex;
	align-items: baseline;
	justify-content: space-between;
	gap: 12px;
	margin-bottom: 20px;
}
.maintenance-link {
	display: inline-flex;
	align-items: center;
	gap: 4px;
	flex-shrink: 0;
	color: var(--el-color-primary);
	font-size: 13px;
	text-decoration: none;
	&:hover {
		color: var(--el-color-primary-light-3);
	}
}
.panel-description {
	color: var(--el-text-color-secondary);
	font-size: 13px;
	line-height: 1.7;
	margin: 0;
}
.inspector :deep(.el-input-number) {
	width: 216px;
}
.input-with-unit {
	display: flex;
	align-items: center;
	gap: 24px;
}
.input-with-unit > span {
	font-size: 16px;
}
.field-help {
	flex-basis: 100%;
	width: 100%;
	color: var(--risk-muted);
	margin: 7px 0 0;
	font-size: 13px;
	line-height: 1.7;
}
.readonly-field {
	box-sizing: border-box;
	width: 100%;
	padding: 9px 14px;
	background: var(--risk-canvas);
	border: 1px solid var(--risk-input-border);
	border-radius: 6px;
	color: var(--risk-muted);
	font-size: 14px;
	line-height: 22px;
}
.context-note {
	display: flex;
	align-items: flex-start;
	gap: 10px;
	background: var(--risk-selected);
	border-radius: 6px;
	padding: 15px 13px;
	color: var(--risk-muted);
	font-size: 13px;
	line-height: 1.8;
}
.context-note .el-icon {
	margin-top: 2px;
	font-size: 18px;
	color: var(--el-color-primary);
	flex-shrink: 0;
}
.switch-caption {
	color: var(--risk-muted);
	margin-left: 12px;
	font-size: 13px;
}
.detail-copy {
	color: var(--risk-muted);
	line-height: 1.9;
	font-size: 14px;
	margin: 20px 0;
}
.explanation-row {
	display: flex;
	justify-content: space-between;
	gap: 20px;
	padding: 20px 0;
	border-bottom: 1px solid var(--risk-border);
	color: var(--risk-muted);
	font-size: 13px;
	strong {
		font-weight: 500;
		color: var(--risk-text);
	}
}
.risk-preview {
	max-width: calc(100vw - 32px);
	--el-dialog-padding-primary: 26px;
	border-radius: 12px;
}
.risk-preview :deep(.el-dialog__title) {
	font-weight: 600;
}
.preview-intro {
	color: var(--risk-muted);
	font-size: 13px;
	line-height: 1.8;
	margin: 0 0 23px;
}
.risk-preview .el-form-item {
	margin-bottom: 20px;
}
.preview-result {
	border-radius: 8px;
	padding: 18px;
	margin-top: 12px;
	background: var(--risk-success-bg);
	border: 1px solid #34bf9540;
	p {
		font-size: 13px;
		line-height: 1.7;
		margin: 10px 0 0;
		color: var(--risk-muted);
	}
}
.preview-result.result-blocked {
	background: #ef444408;
	border-color: #ef444435;
}
.result-heading {
	display: flex;
	align-items: center;
	gap: 8px;
	color: #239e76;
	.el-icon {
		font-size: 20px;
	}
}
.result-blocked .result-heading {
	color: #ef4444;
}
.preview-result .result-message {
	color: var(--risk-text);
}
.path-step {
	display: inline-flex;
	align-items: center;
	gap: 5px;
}
.result-path {
	display: flex;
	flex-wrap: wrap;
	align-items: center;
	gap: 5px;
	margin-top: 15px;
	font-size: 11px;
	color: var(--risk-muted);
}

.load-error {
	margin: auto;
	padding: 30px;
	text-align: center;
}
.save-error {
	padding: 10px 26px;
	color: var(--el-color-danger);
}
.legacy-users {
	display: flex;
	flex-wrap: wrap;
	gap: 8px;
}
@media (max-width: 1200px) {
	.save-state {
		display: none;
	}
}
@media (max-width: 760px) {
	.page-header {
		padding: 12px;
		flex-wrap: wrap;
		gap: 8px;
	}
	.header-settings {
		gap: 8px;
	}
	.header-actions {
		margin-left: auto;
		gap: 8px;
	}
}
</style>
