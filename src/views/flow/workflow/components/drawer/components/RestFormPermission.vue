<script setup lang="ts">
import { computed } from 'vue';
import type { FormPermissionConfig } from '/@/api/flow/flow/types';
import { isValidFormPermissionUrl } from '/@/views/flow/workflow/utils/formPermissions';

const props = defineProps<{ modelValue?: FormPermissionConfig }>();
const emit = defineEmits<{ 'update:modelValue': [value: FormPermissionConfig] }>();
const enabled = computed(() => props.modelValue?.enabled === true);
const url = computed(() => props.modelValue?.url || '');
const invalidUrl = computed(() => enabled.value && !isValidFormPermissionUrl(url.value));
</script>

<template>
	<div class="mb-4 space-y-3">
		<el-switch
			:model-value="enabled"
			active-text="REST 表单权限"
			@update:model-value="emit('update:modelValue', { enabled: $event === true, url })"
		/>
		<template v-if="enabled">
			<el-input
				:model-value="url"
				aria-label="REST 表单权限接口地址"
				placeholder="请输入完整的 HTTP(S) 接口地址"
				@update:model-value="emit('update:modelValue', { enabled: true, url: $event.trim() })"
			/>
			<p v-if="invalidUrl" role="alert" class="text-sm text-red-500">请输入完整的 HTTP(S) URL，不能包含账号或片段</p>
			<p class="text-sm text-gray-500 dark:text-gray-400">打开表单时查询字段权限，返回的字段覆盖下方静态配置。查询失败时无法填写或办理。</p>
		</template>
	</div>
</template>
