<template>
	<div class="ai-flow-node-type-picker">
		<div class="px-3 pt-1 pb-2">
			<el-input
				ref="inputRef"
				v-model="keyword"
				clearable
				size="small"
				:placeholder="$t('aiFlowMessages.searchNodes')"
				:prefix-icon="Search"
				:aria-label="$t('aiFlowMessages.searchNodes')"
				@keydown="handleKeydown"
			/>
		</div>
		<div ref="listRef" class="overflow-auto px-1" :style="{ maxHeight }" role="listbox" :aria-label="$t('aiFlowMessages.addNode')">
			<template v-if="categories.length">
				<div v-for="category in categories" :key="category.key" class="mb-2 last:mb-0">
					<div v-if="category.label" class="px-3 pt-1 pb-1.5 text-xs font-semibold tracking-wide text-slate-500 dark:text-slate-400">
						{{ category.label }}
					</div>
					<div :class="columns === 2 ? 'grid grid-cols-2 gap-x-4' : ''">
						<div
							v-for="item in category.items"
							:key="item.type"
							:data-index="item.index"
							role="option"
							:aria-selected="item.index === activeIndex"
							class="flex items-center gap-3 px-3 py-2 text-sm rounded-md cursor-pointer transition-colors text-slate-700 dark:text-slate-200"
							:class="
								item.index === activeIndex
									? 'bg-blue-50 text-blue-600 dark:bg-blue-500/15 dark:text-blue-300'
									: 'hover:bg-blue-50 dark:hover:bg-blue-500/10'
							"
							@mouseenter="activeIndex = item.index"
							@click="emit('select', item.type)"
						>
							<svg-icon :size="20" :class="['shrink-0', 'node-icon', 'node-icon--' + item.type]" :name="`local-${item.type}`" />
							<span class="truncate">{{ item.name }}</span>
						</div>
					</div>
				</div>
			</template>
			<div v-else class="py-6 text-sm text-center text-slate-400">{{ $t('aiFlowMessages.noNodesAvailable') }}</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { Search } from '@element-plus/icons-vue';
import type { InputInstance } from 'element-plus';
import { getGroupedNodeTypes, getSortedCategories } from '../nodes/nodeTypes';

defineOptions({ name: 'NodeTypePicker' });

const props = withDefaults(defineProps<{ allowedTypes: string[]; columns?: 1 | 2; maxHeight?: string }>(), {
	columns: 1,
	maxHeight: '360px',
});

const emit = defineEmits<{ select: [type: string]; close: [] }>();

const keyword = ref('');
const activeIndex = ref(0);
const inputRef = ref<InputInstance>();
const listRef = ref<HTMLElement>();

// 匹配度：名称前缀 > 名称包含 > 类型 > 描述；0 表示不匹配
function matchScore(item: { name: string; type: string; description?: string }, search: string): number {
	const name = item.name.toLowerCase();
	if (name.startsWith(search)) return 4;
	if (name.includes(search)) return 3;
	if (item.type.toLowerCase().includes(search)) return 2;
	return String(item.description || '')
		.toLowerCase()
		.includes(search)
		? 1
		: 0;
}

const categories = computed(() => {
	const search = keyword.value.trim().toLowerCase();
	const allowed = new Set(props.allowedTypes);
	const grouped = getGroupedNodeTypes();
	const sorted = getSortedCategories();
	if (search) {
		// 搜索时改为按匹配度排序的一维列表，Enter 选中最相关的节点
		const items = sorted
			.flatMap((category) => grouped[category.key] || [])
			.filter((item) => allowed.has(item.type))
			.map((item) => ({ type: item.type as string, name: item.name, score: matchScore({ ...item, type: item.type as string }, search) }))
			.filter((item) => item.score > 0)
			.sort((a, b) => b.score - a.score)
			.map((item, index) => ({ type: item.type, name: item.name, index }));
		return items.length ? [{ key: 'search', label: '', items }] : [];
	}
	let index = 0;
	return sorted
		.map((category) => ({
			key: category.key,
			label: category.label,
			items: (grouped[category.key] || [])
				.filter((item) => allowed.has(item.type))
				.map((item) => ({ type: item.type as string, name: item.name, index: 0 })),
		}))
		.filter((category) => category.items.length > 0)
		.map((category) => ({ ...category, items: category.items.map((item) => ({ ...item, index: index++ })) }));
});

const flatItems = computed(() => categories.value.flatMap((category) => category.items));

watch(keyword, () => {
	activeIndex.value = 0;
});

watch(activeIndex, (index) => {
	nextTick(() => listRef.value?.querySelector(`[data-index="${index}"]`)?.scrollIntoView({ block: 'nearest' }));
});

function handleKeydown(event: Event | KeyboardEvent) {
	if (!(event instanceof KeyboardEvent)) return;
	const total = flatItems.value.length;
	if (event.key === 'ArrowDown' && total) {
		event.preventDefault();
		activeIndex.value = (activeIndex.value + 1) % total;
	} else if (event.key === 'ArrowUp' && total) {
		event.preventDefault();
		activeIndex.value = (activeIndex.value - 1 + total) % total;
	} else if (event.key === 'Enter') {
		event.preventDefault();
		const item = flatItems.value[activeIndex.value];
		if (item) emit('select', item.type);
	} else if (event.key === 'Escape') {
		event.preventDefault();
		emit('close');
	}
}

defineExpose({
	focus: () => inputRef.value?.focus(),
	reset: () => {
		keyword.value = '';
		activeIndex.value = 0;
	},
});
</script>
