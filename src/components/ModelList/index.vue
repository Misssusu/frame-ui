<template>
	<div class="w-full">
		<el-popover
			v-model:visible="dropdownVisible"
			placement="bottom-end"
			trigger="click"
			:width="320"
			:teleported="true"
			:show-arrow="false"
			popper-class="ai-model-list-popper !z-[9999] !border-0 !bg-transparent !p-0 !shadow-none"
		>
			<template #reference>
				<button
					data-chat-model-select
					type="button"
					:aria-label="$t('aiChatUi.selectModel')"
					:aria-expanded="dropdownVisible"
					:title="selectedModel?.name"
					class="group flex min-h-9 w-full cursor-pointer items-center justify-between gap-2 text-left focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary/40"
					:class="
						plain
							? 'border-0 bg-transparent px-1 py-1 text-[var(--el-text-color-regular)] shadow-none transition-colors hover:text-[var(--el-text-color-primary)]'
							: 'h-9 rounded-lg border border-base-300/70 bg-base-100/95 px-2.5 shadow-sm transition-all hover:border-primary/40 hover:bg-base-200/60 hover:shadow-md dark:border-base-content/10 dark:bg-base-100/90'
					"
				>
					<span
						v-if="!plain"
						class="flex items-center justify-center w-6 h-6 transition-colors rounded-md shrink-0 bg-base-200 text-base-content/55 group-hover:text-primary"
					>
						<el-icon><Cpu /></el-icon>
					</span>
					<span
						class="min-w-0 flex-1 text-sm leading-5"
						:class="plain ? 'font-normal [overflow-wrap:anywhere]' : 'truncate font-semibold text-base-content'"
					>
						{{ referenceLabel }}
					</span>
					<el-icon class="text-base transition-colors shrink-0 text-base-content/45 group-hover:text-base-content/65">
						<ArrowDown />
					</el-icon>
				</button>
			</template>

			<ul
				class="m-0 flex max-h-80 w-80 max-w-[calc(100vw-2rem)] flex-col gap-1 overflow-y-auto bg-base-100 p-2"
				:class="plain ? 'rounded-lg border-0 shadow-sm' : 'rounded-xl border border-base-300/60 shadow-2xl dark:border-base-content/10'"
			>
				<li v-for="model in models" :key="model.id" class="list-none">
					<button
						type="button"
						@click="selectModel(model)"
						:title="model.name"
						:class="{
							'bg-primary/10 text-primary': selectedModel?.id === model.id,
							'bg-transparent text-base-content hover:bg-base-200/70': selectedModel?.id !== model.id,
						}"
						class="flex w-full cursor-pointer items-center gap-3 rounded-lg border-0 px-2.5 py-2 text-left transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary/40"
					>
						<span
							v-if="!plain"
							class="flex items-center justify-center w-8 h-8 text-base transition-colors rounded-lg shrink-0"
							:class="selectedModel?.id === model.id ? 'bg-primary/10 text-primary' : 'bg-base-200 text-base-content/45'"
						>
							<el-icon><Cpu /></el-icon>
						</span>
						<span class="flex-1 min-w-0 text-sm font-medium leading-5 truncate">
							{{ model.name }}
						</span>
						<el-icon v-if="selectedModel?.id === model.id" class="text-base shrink-0 text-primary">
							<Check />
						</el-icon>
					</button>
				</li>

				<li v-if="models.length === 0" class="list-none">
					<div class="px-3 py-6 text-sm text-center pointer-events-none text-base-content/55">{{ $t('aiChatUi.noModelsAvailable') }}</div>
				</li>
			</ul>
		</el-popover>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { watchDebounced } from '@vueuse/core';
import { ArrowDown, Check, Cpu } from '@element-plus/icons-vue';
import { list } from '/@/api/knowledge/aiModel';
import { Local } from '/@/utils/storage';
import { AiModelType, isChatThinkingSupported, isChatVisionEnabled } from '/@/utils/aiModel';

interface AiModel {
	id: string;
	modelName: string;
	name: string;
	modelType: AiModelType;
	provider: string;
	extData?: string;
}

interface Props {
	// 聊天顶部使用轻量文字入口，表单内保留默认选择器样式。
	plain?: boolean;
	// 紧凑入口仅显示模型名，悬停和下拉列表仍保留完整名称。
	shortLabel?: boolean;
	modelType: AiModelType | AiModelType[];
	supportJson?: boolean;
	// 深度思考助手独立记忆选择，只展示支持运行时开启思考的 Chat 模型。
	thinkingOnly?: boolean;
	visionOnly?: boolean;
}

const props = defineProps<Props>();
const models = ref<AiModel[]>([]);
const selectedModel = ref<AiModel | null>(null);
const dropdownVisible = ref(false);
const referenceLabel = computed(() => {
	if (props.shortLabel) {
		return selectedModel.value?.modelName || selectedModel.value?.name || i18n.global.t('aiChatUi.selectAModel');
	}
	const name = selectedModel.value?.name;
	return (props.plain ? name?.replace(':', ' · ') : name) || i18n.global.t('aiChatUi.selectAModel');
});

const emit = defineEmits(['update:model', 'change', 'model-change']);

const normalizedModelTypes = computed<AiModelType[]>(() => (Array.isArray(props.modelType) ? props.modelType : [props.modelType]));

const storageKey = computed(() => {
	const suffix = `${props.thinkingOnly ? ':thinking' : ''}${props.visionOnly ? ':vision' : ''}`;
	return `selectedAiModel:${normalizedModelTypes.value.join('-')}${suffix}`;
});
const requestKey = computed(
	() =>
		`${normalizedModelTypes.value.join('|')}::${props.supportJson ? '1' : '0'}::${props.thinkingOnly ? '1' : '0'}::${props.visionOnly ? '1' : '0'}`
);

const supportStructuredJson = (model: AiModel): boolean => {
	if (!model.extData) {
		return false;
	}

	try {
		const extData = JSON.parse(model.extData);
		return Boolean(extData && typeof extData === 'object' && !Array.isArray(extData) && extData.json === true);
	} catch {
		return false;
	}
};

const selectModel = (model: AiModel) => {
	selectedModel.value = model;
	Local.set(storageKey.value, model);
	dropdownVisible.value = false;
	emit('model-change', model);
};

const loadModels = async () => {
	try {
		const res = await list({});
		let filteredModels = res.data.filter((model: AiModel) => normalizedModelTypes.value.includes(model.modelType));

		if (props.thinkingOnly) {
			filteredModels = filteredModels.filter((model: AiModel) => model.modelType === AiModelType.Chat && isChatThinkingSupported(model.provider));
		}

		if (props.visionOnly) {
			filteredModels = filteredModels.filter((model: AiModel) => isChatVisionEnabled(model.extData));
		}

		// JSON 筛选与普通聊天共享缓存；判断缓存是否失效时保留筛选前的可用模型。
		const availableModels = filteredModels;
		if (props.supportJson) {
			filteredModels = filteredModels.filter((model: AiModel) => supportStructuredJson(model));
		}

		models.value = filteredModels;

		if (props.supportJson) {
			selectedModel.value = models.value[0] || null;
		} else {
			const storedModel = Local.get(storageKey.value);
			selectedModel.value = (storedModel ? models.value.find((m) => m.id === storedModel.id) || models.value[0] : models.value[0]) || null;
		}

		if (selectedModel.value) {
			Local.set(storageKey.value, selectedModel.value);
		} else {
			const storedModel = Local.get(storageKey.value);
			if (!props.supportJson || !availableModels.some((model: AiModel) => model.id === storedModel?.id)) {
				Local.remove(storageKey.value);
			}
			emit('update:model', null);
			emit('change', null);
		}
	} catch (error) {
		void error;
		models.value = [];
	}
};

void loadModels();
watchDebounced(
	requestKey,
	() => {
		void loadModels();
	},
	{ debounce: 300 }
);

// selectedModel 变化时通知父组件
watch(selectedModel, (newVal, oldVal) => {
	if (newVal && newVal.id !== oldVal?.id) {
		emit('update:model', newVal);
		emit('change', newVal);
	}
});
</script>
