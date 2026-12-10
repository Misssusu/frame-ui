<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, nextTick, shallowRef } from 'vue';
import { tryOnUnmounted, watchImmediate } from '@vueuse/core';
import { Rank } from '@element-plus/icons-vue';
import Sortable from 'sortablejs';
import { getProviderLabel, getProviderLogoUrl } from '/@/utils/aiModel';
import type { ProviderRecord } from '../types';

const props = defineProps<{
	providers: ProviderRecord[];
	currentId?: string | number;
	loading?: boolean;
	sorting?: boolean;
	providerModelKeywords?: Record<string, string[]>;
}>();

const emit = defineEmits<{
	(e: 'select', provider: ProviderRecord): void;
	(e: 'reset'): void;
	(e: 'add'): void;
	(e: 'sync'): void;
	(e: 'sort', providerIds: Array<string | number>): void;
}>();

const keyword = shallowRef('');
const listRef = shallowRef<HTMLElement>();
const sortableRef = shallowRef<Sortable | null>(null);

const getProviderModelKeywords = (provider: ProviderRecord) => {
	const keys = [provider.id !== undefined && provider.id !== null ? String(provider.id) : '', provider.provider].filter((key): key is string =>
		Boolean(key)
	);
	return Array.from(new Set(keys.flatMap((key) => props.providerModelKeywords?.[key] || [])));
};

const isCurrentProvider = (provider: ProviderRecord) =>
	props.currentId !== undefined &&
	props.currentId !== null &&
	(provider.id !== undefined && provider.id !== null
		? String(provider.id) === String(props.currentId)
		: provider.provider === String(props.currentId));

const filteredProviders = computed(() => {
	const searchText = keyword.value.trim().toLowerCase();
	return props.providers.filter((provider) => {
		const matchesKeyword =
			!searchText ||
			[provider.name, provider.provider, getProviderLabel(provider.provider), ...getProviderModelKeywords(provider)]
				.filter(Boolean)
				.some((item) => String(item).toLowerCase().includes(searchText));
		return matchesKeyword;
	});
});

const dragDisabled = computed(() => Boolean(props.loading || props.sorting || keyword.value.trim()));
const providerOrderKey = computed(() => props.providers.map((provider) => `${provider.id ?? provider.provider}:${provider.provider}`).join('|'));

function destroySortable() {
	sortableRef.value?.destroy();
	sortableRef.value = null;
}

function handleSortEnd(event: Sortable.SortableEvent) {
	if (dragDisabled.value) {
		nextTick(initProviderSortable);
		return;
	}

	const { oldIndex, newIndex } = event;
	if (oldIndex === undefined || newIndex === undefined || oldIndex === newIndex) {
		nextTick(initProviderSortable);
		return;
	}

	const orderedProviders = [...filteredProviders.value];
	const movedProvider = orderedProviders.splice(oldIndex, 1)[0];
	if (!movedProvider) {
		nextTick(initProviderSortable);
		return;
	}

	orderedProviders.splice(newIndex, 0, movedProvider);
	const providerIds = orderedProviders.map((provider) => provider.id).filter((id): id is string | number => id !== undefined);
	if (providerIds.length !== props.providers.length) {
		nextTick(initProviderSortable);
		return;
	}

	emit('sort', providerIds);
	nextTick(initProviderSortable);
}

function initProviderSortable() {
	destroySortable();

	if (!listRef.value || dragDisabled.value) {
		return;
	}

	sortableRef.value = Sortable.create(listRef.value, {
		handle: '.provider-sort-handle',
		draggable: '.provider-sort-item',
		animation: 300,
		disabled: dragDisabled.value,
		ghostClass: 'provider-sort-ghost',
		onEnd: handleSortEnd,
	});
}

const handleReset = () => {
	keyword.value = '';
	emit('reset');
};

watchImmediate(
	[providerOrderKey, dragDisabled],
	() => {
		if (dragDisabled.value) {
			destroySortable();
			return;
		}
		nextTick(initProviderSortable);
	},
	{ flush: 'post' }
);

tryOnUnmounted(destroySortable);
</script>

<template>
	<aside class="flex w-80 min-w-80 h-full flex-col border-r border-[var(--el-border-color-light)] bg-[var(--el-bg-color)]">
		<div class="p-3 border-b border-[var(--el-border-color-lighter)]">
			<div class="flex gap-2.5">
				<el-input v-model="keyword" clearable :placeholder="t('aiModelUi.searchProvidersOrModels')" prefix-icon="Search" />
				<el-button icon="Refresh" @click="handleReset">{{ t('aiModelUi.reset') }}</el-button>
			</div>
		</div>

		<div ref="listRef" v-loading="loading" class="min-h-0 flex-1 overflow-auto p-2">
			<button
				v-for="provider in filteredProviders"
				:key="provider.id"
				type="button"
				class="provider-sort-item grid w-full grid-cols-[36px_minmax(0,1fr)_auto] items-center gap-2.5 mb-1.5 p-2.5 border rounded-lg text-left cursor-pointer text-[var(--el-text-color-primary)] hover:border-[var(--el-color-primary-light-7)] hover:bg-[var(--el-color-primary-light-9)]"
				:class="
					isCurrentProvider(provider)
						? 'border-[var(--el-color-primary-light-7)] bg-[var(--el-color-primary-light-9)]'
						: 'border-transparent bg-transparent'
				"
				@click="emit('select', provider)"
			>
				<img
					class="w-8 h-8 rounded-lg object-contain bg-[var(--el-fill-color-light)]"
					:src="getProviderLogoUrl(provider.provider, provider.logoKey)"
					:alt="provider.name"
				/>
				<span class="grid min-w-0 gap-0.5">
					<span class="truncate font-semibold">{{ provider.name || getProviderLabel(provider.provider) }}</span>
					<span class="truncate text-xs text-[var(--el-text-color-secondary)]">{{ provider.provider }}</span>
				</span>
				<el-icon class="provider-sort-handle" :class="{ 'is-disabled': dragDisabled }" @click.stop>
					<Rank />
				</el-icon>
			</button>

			<el-empty v-if="!filteredProviders.length && !loading" :image-size="96" :description="t('aiModelUi.noProviders')" />
		</div>

		<div class="grid grid-cols-2 gap-2.5 p-3 border-t border-[var(--el-border-color-lighter)]">
			<el-button icon="Plus" type="primary" @click="emit('add')">{{ t('aiModelUi.addProvider') }}</el-button>
			<el-button icon="Refresh" @click="emit('sync')">{{ t('aiModelUi.syncCache') }}</el-button>
		</div>
	</aside>
</template>

<style scoped>
.provider-sort-handle {
	cursor: move;
	color: var(--el-text-color-secondary);
}

.provider-sort-handle.is-disabled {
	cursor: not-allowed;
	opacity: 0.45;
}

:deep(.provider-sort-ghost) {
	opacity: 0.7;
	background: var(--el-color-primary-light-9);
}
</style>
