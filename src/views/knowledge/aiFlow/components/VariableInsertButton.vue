<template>
	<el-dropdown trigger="click" max-height="320px" :disabled="disabled" @command="handleCommand">
		<el-button size="small" :disabled="disabled">
			<el-icon class="mr-1"><Plus /></el-icon>{{ $t('aiFlowMessages.insertVariable') }}
		</el-button>
		<template #dropdown>
			<el-dropdown-menu>
				<template v-if="entries.length">
					<li v-for="entry in entries" :key="entry.key" class="list-none">
						<div v-if="entry.isGroup" class="px-4 pt-2 pb-1 text-xs text-gray-400 select-none">{{ entry.label }}</div>
						<el-dropdown-item v-else :command="entry.command">{{ entry.label }}</el-dropdown-item>
					</li>
				</template>
				<el-dropdown-item v-else disabled>{{ $t('aiFlowMessages.noUpstreamVariables') }}</el-dropdown-item>
			</el-dropdown-menu>
		</template>
	</el-dropdown>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { Plus } from '@element-plus/icons-vue';
import type { PreviousNodeOutput } from '../types/panel';

defineOptions({ name: 'VariableInsertButton' });

const props = withDefaults(defineProps<{ previousOutputParams: PreviousNodeOutput[]; disabled?: boolean }>(), { disabled: false });

const emit = defineEmits<{ pick: [value: { source: string; outputName: string }] }>();

// 分组标题与变量项展开为一维列表，便于在下拉菜单中渲染
const entries = computed(() =>
	props.previousOutputParams.flatMap((group) => {
		const outputs = (group.list || []).filter((output) => Boolean(output.name));
		if (!outputs.length) return [];
		return [
			{ key: `group:${group.id}`, label: group.name, isGroup: true, command: undefined },
			...outputs.map((output) => ({
				key: `${group.id}.${output.name}`,
				label: output.name as string,
				isGroup: false,
				command: { source: `${group.id}.${output.name}`, outputName: output.name as string },
			})),
		];
	})
);

function handleCommand(command: { source: string; outputName: string }) {
	emit('pick', command);
}
</script>
