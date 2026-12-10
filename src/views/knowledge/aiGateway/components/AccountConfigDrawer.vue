<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, reactive, shallowRef } from 'vue';
import { updateGatewayAccount } from '/@/api/knowledge/aiGateway';
import { useMessage } from '/@/hooks/message';
import type { GatewayAccount } from '/@/types/aiGateway';
import { errorMessage, millionsToTokens, tokensToMillions } from '../model';

const emit = defineEmits<{ saved: [account: GatewayAccount] }>();
const message = useMessage();
const visible = shallowRef(false);
const saving = shallowRef(false);
const account = shallowRef<GatewayAccount>();
const originalTpmLimit = shallowRef<number | null>(null);
const tpmChanged = shallowRef(false);
const ipRulesError = shallowRef('');
const maskingWordsError = shallowRef('');
const form = reactive<{
	status: '0' | '1';
	rpmLimit: number | null;
	tpmLimitMillions: number | null;
	concurrencyLimit: number | null;
	allowedIps: string;
	gatewayMaskingEnabled: boolean;
	maskingWordsText: string;
}>({
	status: '1',
	rpmLimit: null,
	tpmLimitMillions: null,
	concurrencyLimit: null,
	allowedIps: '',
	gatewayMaskingEnabled: false,
	maskingWordsText: '',
});

const subject = computed(() =>
	account.value?.accountType === 'TENANT' ? t('aiGatewayUi.defaultTenantPolicy') : account.value?.username || t('aiGatewayUi.user')
);
const isTenant = computed(() => account.value?.accountType === 'TENANT');

const open = (value: GatewayAccount) => {
	account.value = value;
	originalTpmLimit.value = value.tpmLimit;
	tpmChanged.value = false;
	ipRulesError.value = '';
	maskingWordsError.value = '';
	Object.assign(form, {
		status: value.status,
		rpmLimit: value.rpmLimit,
		tpmLimitMillions: value.tpmLimit === null ? null : tokensToMillions(value.tpmLimit),
		concurrencyLimit: value.concurrencyLimit,
		allowedIps: value.allowedIps ?? '',
		gatewayMaskingEnabled: value.gatewayMaskingEnabled ?? false,
		maskingWordsText: (value.gatewayMaskingWords ?? []).join('\n'),
	});
	visible.value = true;
};

const submit = async () => {
	if (!account.value) return;
	const maskingWords = [
		...new Set(
			form.maskingWordsText
				.split('\n')
				.map((word) => word.trim())
				.filter(Boolean)
		),
	];
	maskingWordsError.value =
		isTenant.value && (maskingWords.length > 200 || maskingWords.some((word) => word.length > 256)) ? t('aiGatewayUi.maskingWordsInvalid') : '';
	if (maskingWordsError.value) return;
	saving.value = true;
	try {
		const tpmLimit = tpmChanged.value ? (form.tpmLimitMillions === null ? null : millionsToTokens(form.tpmLimitMillions)) : originalTpmLimit.value;
		const { data } = await updateGatewayAccount(account.value.id, {
			status: form.status,
			rpmLimit: form.rpmLimit,
			tpmLimit,
			concurrencyLimit: form.concurrencyLimit,
			...(isTenant.value
				? { allowedIps: form.allowedIps, gatewayMaskingEnabled: form.gatewayMaskingEnabled, gatewayMaskingWords: maskingWords }
				: {}),
		});
		form.allowedIps = data.allowedIps ?? '';
		ipRulesError.value = '';
		message.success(t('aiGatewayUi.accountConfigurationSaved'));
		visible.value = false;
		emit('saved', data);
	} catch (error) {
		const msg = errorMessage(error);
		if (isTenant.value) {
			ipRulesError.value = msg;
		}
		message.error(msg);
	} finally {
		saving.value = false;
	}
};

defineExpose({ open });
</script>

<template>
	<el-drawer v-model="visible" :title="t('aiGatewayUi.configurationTitle', { name: subject })" size="460px">
		<el-form label-position="top">
			<el-form-item :label="t('aiGatewayUi.accountStatus')">
				<el-radio-group v-model="form.status">
					<el-radio-button value="1">{{ t('aiGatewayUi.enable') }}</el-radio-button>
					<el-radio-button value="0">{{ t('aiGatewayUi.disable') }}</el-radio-button>
				</el-radio-group>
			</el-form-item>
			<template v-if="isTenant">
				<el-form-item :label="t('aiGatewayUi.dataMasking')">
					<template #label>{{ t('aiGatewayUi.dataMasking') }} <tip :content="t('aiGatewayUi.maskingScope')" /></template>
					<el-switch v-model="form.gatewayMaskingEnabled" :disabled="saving" :aria-label="t('aiGatewayUi.maskingSwitch')" />
					<span class="ml-2 text-sm">{{ form.gatewayMaskingEnabled ? t('aiGatewayUi.maskingEnabled') : t('aiGatewayUi.maskingDisabled') }}</span>
				</el-form-item>
				<el-form-item :label="t('aiGatewayUi.maskingWords')" :error="maskingWordsError">
					<template #label>{{ t('aiGatewayUi.maskingWords') }} <tip :content="t('aiGatewayUi.maskingRules')" /></template>
					<el-input
						v-model="form.maskingWordsText"
						type="textarea"
						:rows="4"
						:disabled="saving"
						:aria-label="t('aiGatewayUi.maskingWords')"
						:placeholder="t('aiGatewayUi.maskingWordsHint')"
						@input="maskingWordsError = ''"
					/>
				</el-form-item>
			</template>
			<el-form-item :label="t('aiGatewayUi.rpmRequestsPerMinute')">
				<el-input-number
					v-model="form.rpmLimit"
					:min="0"
					:precision="0"
					controls-position="right"
					class="w100"
					:placeholder="t('aiGatewayUi.leaveEmpty')"
				/>
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.tpmMillionTokensPerMinute')">
				<el-input-number
					v-model="form.tpmLimitMillions"
					:min="0"
					:precision="6"
					:step="0.1"
					controls-position="right"
					class="w100"
					:placeholder="t('aiGatewayUi.leaveEmpty')"
					@change="tpmChanged = true"
				/>
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.concurrentRequests')">
				<el-input-number
					v-model="form.concurrencyLimit"
					:min="0"
					:precision="0"
					controls-position="right"
					class="w100"
					:placeholder="t('aiGatewayUi.leaveEmpty')"
				/>
			</el-form-item>
			<el-form-item v-if="isTenant" :label="t('aiGatewayUi.sourceIpAllowlist')" :error="ipRulesError">
				<template #label>
					{{ t('aiGatewayUi.sourceIpAllowlist') }} <tip :content="t('aiGatewayUi.supportsExactIpv4Ipv6AddressesCidrAndTrailingIpv4')" />
				</template>
				<el-input
					v-model="form.allowedIps"
					type="textarea"
					:rows="6"
					:maxlength="16384"
					:placeholder="t('aiGatewayUi.enterOneRulePerLineOrSeparateRulesWith')"
					@input="ipRulesError = ''"
				/>
			</el-form-item>
		</el-form>
		<template #footer>
			<el-button @click="visible = false">{{ t('aiGatewayUi.cancel') }}</el-button>
			<el-button type="primary" :loading="saving" @click="submit">{{ t('aiGatewayUi.save') }}</el-button>
		</template>
	</el-drawer>
</template>
