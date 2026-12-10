<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, reactive, shallowRef } from 'vue';
import { adjustGatewayQuota, changeGatewayQuotaMode } from '/@/api/knowledge/aiGateway';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { GatewayAccount, GatewayPeriod } from '/@/types/aiGateway';
import { errorMessage, formatTokens, gatewayPeriods, getPeriodValues, millionsToTokens, periodLabel, tokensToMillions } from '../model';

type QuotaOperation = 'INCREASE' | 'DECREASE' | 'SET_LIMITED' | 'CLEAR_LIMIT';

const emit = defineEmits<{ saved: [account: GatewayAccount] }>();
const message = useMessage();
const messageBox = useMessageBox();
const visible = shallowRef(false);
const saving = shallowRef(false);
const account = shallowRef<GatewayAccount>();
const form = reactive<{
	periodType: GatewayPeriod;
	operation: QuotaOperation;
	adjustmentMillions: number | undefined;
	limitMillions: number | undefined;
	reason: string;
}>({ periodType: 'DAILY', operation: 'SET_LIMITED', adjustmentMillions: undefined, limitMillions: undefined, reason: '' });

const rawValues = computed(() => {
	const values = account.value ? getPeriodValues(account.value, form.periodType) : { limit: null, used: 0, reserved: 0 };
	return {
		limit: values.limit === null ? null : Number(values.limit),
		used: Number(values.used),
		reserved: Number(values.reserved),
	};
});
const hasFiniteLimit = computed(() => rawValues.value.limit !== null);
const isAdjustment = computed(() => form.operation === 'INCREASE' || form.operation === 'DECREASE');
const clearLabel = computed(() =>
	account.value?.accountType === 'USER' ? t('aiGatewayUi.restoreTenantInheritance') : t('aiGatewayUi.setToUnlimited')
);
const committedTokens = computed(() => rawValues.value.used + rawValues.value.reserved);
const reducibleTokens = computed(() => Math.max(0, (rawValues.value.limit ?? 0) - committedTokens.value));
const maxDecreaseMillions = computed(() => Math.floor(tokensToMillions(reducibleTokens.value) * 10) / 10);
const decreaseDisabled = computed(() => maxDecreaseMillions.value < 0.1);
const currentLabel = computed(() => {
	if (rawValues.value.limit !== null) return formatTokens(rawValues.value.limit);
	return account.value?.accountType === 'USER' ? t('aiGatewayUi.inheritTenant') : t('aiGatewayUi.unlimited');
});
const adjustmentTokens = computed(() => {
	if (!isAdjustment.value || form.adjustmentMillions === undefined) return undefined;
	const tokens = millionsToTokens(form.adjustmentMillions);
	return form.operation === 'DECREASE' ? -tokens : tokens;
});
const exceedsDecreaseLimit = computed(
	() => form.operation === 'DECREASE' && adjustmentTokens.value !== undefined && Math.abs(adjustmentTokens.value) > reducibleTokens.value
);
const afterLimit = computed<number | null | undefined>(() => {
	if (form.operation === 'CLEAR_LIMIT') return null;
	if (form.operation === 'SET_LIMITED') return form.limitMillions === undefined ? undefined : millionsToTokens(form.limitMillions);
	if (rawValues.value.limit === null || adjustmentTokens.value === undefined) return undefined;
	return rawValues.value.limit + adjustmentTokens.value;
});
const afterLabel = computed(() => {
	if (afterLimit.value === undefined) return t('aiGatewayUi.awaitingInput');
	if (afterLimit.value === null) return clearLabel.value.replace(t('aiGatewayUi.changeTo'), '');
	if (exceedsDecreaseLimit.value) return t('aiGatewayUi.belowTheSafeMinimum');
	return formatTokens(afterLimit.value);
});

const resetOperation = () => {
	form.operation = hasFiniteLimit.value ? 'INCREASE' : 'SET_LIMITED';
	form.adjustmentMillions = undefined;
	form.limitMillions = undefined;
};

const handleOperationChange = () => {
	form.adjustmentMillions = undefined;
};

const open = (value: GatewayAccount, period: GatewayPeriod = 'DAILY') => {
	account.value = value;
	form.periodType = period;
	form.reason = '';
	resetOperation();
	visible.value = true;
};

const validate = () => {
	if (isAdjustment.value && (form.adjustmentMillions === undefined || form.adjustmentMillions <= 0))
		return t('aiGatewayUi.enterAQuotaAdjustmentGreaterThan0M');
	if (form.operation === 'SET_LIMITED' && (form.limitMillions === undefined || form.limitMillions < 0))
		return t('aiGatewayUi.enterAFiniteQuotaOfAtLeast0M');
	const tokens = isAdjustment.value ? adjustmentTokens.value : form.operation === 'SET_LIMITED' ? millionsToTokens(form.limitMillions!) : null;
	if (tokens !== null && !Number.isSafeInteger(tokens)) return t('aiGatewayUi.quotaExceedsTheSafeIntegerRange');
	if (afterLimit.value !== null && afterLimit.value !== undefined && !Number.isSafeInteger(afterLimit.value))
		return t('aiGatewayUi.adjustedQuotaExceedsTheSafeIntegerRange');
	if (exceedsDecreaseLimit.value)
		return t('aiGatewayUi.theDecreaseCannotExceed', { amount: formatTokens(millionsToTokens(maxDecreaseMillions.value)) });
	if (afterLimit.value !== null && afterLimit.value !== undefined && afterLimit.value < rawValues.value.used + rawValues.value.reserved)
		return t('aiGatewayUi.theAdjustedQuotaCannotBeLessThanTheSum');
	if (form.reason.trim().length < 5 || form.reason.trim().length > 200) return t('aiGatewayUi.theAdjustmentReasonMustContain5To200Characters');
	return '';
};

const submit = async () => {
	if (!account.value) return;
	const validation = validate();
	if (validation) {
		message.warning(validation);
		return;
	}
	try {
		const changeText = isAdjustment.value
			? t('aiGatewayUi.newQuota', {
					operation: form.operation === 'DECREASE' ? t('aiGatewayUi.decrease') : t('aiGatewayUi.increase'),
					amount: formatTokens(Math.abs(adjustmentTokens.value!)),
					quota: afterLabel.value,
			  })
			: t('aiGatewayUi.changeTo2', { quota: afterLabel.value });
		await messageBox.confirm(
			t('aiGatewayUi.changesFromContinue', { period: periodLabel(form.periodType), current: currentLabel.value, change: changeText })
		);
	} catch {
		return;
	}
	saving.value = true;
	try {
		const response = isAdjustment.value
			? await adjustGatewayQuota(account.value.id, {
					periodType: form.periodType,
					adjustmentTokens: adjustmentTokens.value!,
					reason: form.reason.trim(),
			  })
			: await changeGatewayQuotaMode(account.value.id, {
					periodType: form.periodType,
					limited: form.operation === 'SET_LIMITED',
					limitTokens: form.operation === 'SET_LIMITED' ? millionsToTokens(form.limitMillions!) : null,
					reason: form.reason.trim(),
			  });
		message.success(t('aiGatewayUi.quotaUpdated'));
		visible.value = false;
		emit('saved', response.data);
	} catch (error) {
		message.error(errorMessage(error));
	} finally {
		saving.value = false;
	}
};

defineExpose({ open });
</script>

<template>
	<el-dialog
		v-model="visible"
		:title="t('aiGatewayUi.quotaAdjustmentTitle', { name: account?.username || t('aiGatewayUi.defaultTenantPolicy') })"
		width="560px"
		destroy-on-close
	>
		<el-form label-position="top">
			<el-form-item :label="t('aiGatewayUi.quotaPeriod')">
				<el-select v-model="form.periodType" class="w100" @change="resetOperation">
					<el-option v-for="period in gatewayPeriods" :key="period.value" :label="period.label" :value="period.value" />
				</el-select>
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.adjustmentMethod')">
				<el-radio-group v-model="form.operation" @change="handleOperationChange">
					<el-radio-button v-if="hasFiniteLimit" value="INCREASE">{{ t('aiGatewayUi.increaseQuota') }}</el-radio-button>
					<el-radio-button v-if="hasFiniteLimit" value="DECREASE" :disabled="decreaseDisabled">{{ t('aiGatewayUi.decreaseQuota') }}</el-radio-button>
					<el-radio-button v-if="hasFiniteLimit" value="CLEAR_LIMIT">{{ clearLabel }}</el-radio-button>
					<el-radio-button v-else value="SET_LIMITED">{{ t('aiGatewayUi.setAFiniteQuota') }}</el-radio-button>
				</el-radio-group>
			</el-form-item>
			<el-form-item
				v-if="isAdjustment"
				:label="t('aiGatewayUi.quotaOperation', { operation: form.operation === 'DECREASE' ? t('aiGatewayUi.decrease') : t('aiGatewayUi.increase') })"
			>
				<div class="w100">
					<el-input-number
						v-model="form.adjustmentMillions"
						:min="0.1"
						:precision="1"
						:step="0.1"
						:placeholder="
							t('aiGatewayUi.enterQuotaOperation', {
								operation: form.operation === 'DECREASE' ? t('aiGatewayUi.decrease') : t('aiGatewayUi.increase'),
							})
						"
						controls-position="right"
						class="w100"
					/>
					<div
						v-if="form.operation === 'DECREASE'"
						:class="['mt-1.5 text-xs', exceedsDecreaseLimit ? 'text-red-500 dark:text-red-400' : 'text-gray-500 dark:text-gray-400']"
					>
						<span v-if="exceedsDecreaseLimit">{{ t('aiGatewayUi.theDecreaseExceedsTheAvailableQuota') }}</span>
						{{ t('aiGatewayUi.maximumDecrease') }} {{ formatTokens(millionsToTokens(maxDecreaseMillions))
						}}{{ t('aiGatewayUi.theNewQuotaCannotBeLessThanTheSum') }} {{ formatTokens(committedTokens) }}。
					</div>
				</div>
			</el-form-item>
			<el-form-item v-else-if="form.operation === 'SET_LIMITED'" :label="t('aiGatewayUi.finiteQuotaM')">
				<el-input-number v-model="form.limitMillions" :min="0" :precision="1" :step="0.1" controls-position="right" class="w100" />
			</el-form-item>
			<el-descriptions :column="2" border class="mb16">
				<el-descriptions-item :label="t('aiGatewayUi.beforeAdjustment')">{{ currentLabel }}</el-descriptions-item>
				<el-descriptions-item :label="t('aiGatewayUi.afterAdjustment')">{{ afterLabel }}</el-descriptions-item>
				<el-descriptions-item :label="t('aiGatewayUi.used')">{{ formatTokens(rawValues.used) }}</el-descriptions-item>
				<el-descriptions-item :label="t('aiGatewayUi.reserved')">{{ formatTokens(rawValues.reserved) }}</el-descriptions-item>
			</el-descriptions>
			<el-form-item :label="t('aiGatewayUi.adjustmentReason')">
				<el-input
					v-model="form.reason"
					type="textarea"
					:rows="3"
					maxlength="200"
					show-word-limit
					:placeholder="t('aiGatewayUi.enterAReasonWith5200Characters')"
				/>
			</el-form-item>
		</el-form>
		<template #footer>
			<el-button @click="visible = false">{{ t('aiGatewayUi.cancel') }}</el-button>
			<el-button type="primary" :loading="saving" :disabled="exceedsDecreaseLimit" @click="submit">{{
				t('aiGatewayUi.previewAndConfirm')
			}}</el-button>
		</template>
	</el-dialog>
</template>
