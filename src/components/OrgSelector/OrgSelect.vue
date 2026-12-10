<template>
	<OrgSelector :model-value="items" :type="type" :multiple="multiple" :disabled="disabled" :label="label" @update:model-value="change" />
</template>
<script setup lang="ts">
import { computed, ref } from 'vue';
import { useFormItem } from 'element-plus';
import type { OrgRef, OrgType, OrgValue } from '/@/types/org';
import OrgSelector from './index.vue';
import type { OrgItem } from './types';
/**
 * valueType：
 * - id（默认）：v-model 收发 ID，单选 string | null，多选 string[]；回显只能显示本次选中的名称，其余显示 ID
 * - item：v-model 收发 [{ id, name }]，单选也是数组，回显直接用存储的名称
 */
const props = withDefaults(
	defineProps<{ type: OrgType; modelValue?: OrgValue | OrgRef[]; valueType?: 'id' | 'item'; multiple?: boolean; disabled?: boolean; label?: string }>(),
	{ valueType: 'id', multiple: true, disabled: false }
);
const emit = defineEmits<{ 'update:modelValue': [value: string[] | string | null | OrgRef[]] }>();
const { formItem } = useFormItem();
const picked = ref(new Map<string, string>());
const items = computed<OrgItem[]>(() => {
	const value = props.modelValue;
	if (props.valueType === 'item') return ((value as OrgRef[]) || []).map((org) => ({ ...org, type: props.type }));
	const ids = (Array.isArray(value) ? value : value == null || value === '' ? [] : [value]).map(String);
	return ids.map((id) => ({ id, name: picked.value.get(id) ?? id, type: props.type }));
});
function change(next: OrgItem[]) {
	const refs = next.map((item) => ({ id: String(item.id), name: String(item.name || item.roleName || item.postName || item.id) }));
	picked.value = new Map(refs.map((org) => [org.id, org.name]));
	const ids = refs.map((org) => org.id);
	emit('update:modelValue', props.valueType === 'item' ? refs : props.multiple ? ids : ids[0] ?? null);
	void formItem?.validate('change').catch(() => undefined);
}
</script>
