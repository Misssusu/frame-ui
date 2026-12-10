<script setup lang="ts">
import { useVModel } from '@vueuse/core';
import { isValidCallbackUrl } from '../../../utils';

const props = defineProps({
	modelValue: {
		type: String,
	},
});
const emit = defineEmits(['update:modelValue']);

const modelValue = useVModel(props, 'modelValue', emit);
const invalid = computed(() => !isValidCallbackUrl(modelValue.value));
</script>

<template>
	<section aria-labelledby="approval-callback-label">
		<div class="flex items-center gap-2 text-sm font-semibold leading-[22px] text-[var(--el-text-color-primary)]">
			<label id="approval-callback-label" for="approval-callback-url">任务完成通知</label>
			<span class="text-xs font-normal text-[var(--el-text-color-secondary)]">选填</span>
		</div>
		<p id="approval-callback-help" class="mb-3.5 mt-1.5 text-xs leading-5 text-[var(--el-text-color-secondary)]">
			节点任务完成后，向指定接口推送事件通知。
		</p>
		<el-input
			id="approval-callback-url"
			type="textarea"
			show-word-limit
			maxlength="200"
			:rows="3"
			v-model="modelValue"
			resize="vertical"
			:aria-invalid="invalid"
			aria-describedby="approval-callback-help approval-callback-error"
			placeholder="请输入接收通知的接口地址"
		/>
		<p v-if="invalid" id="approval-callback-error" role="alert" class="mb-0 mt-1.5 text-xs leading-5 text-[var(--el-color-danger)]">
			接口地址必须以 http:// 或 https:// 开头
		</p>
	</section>
</template>
