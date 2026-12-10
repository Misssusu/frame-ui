<template>
	<el-select v-model="selectedModel" class="w-full ml-2.5" :disabled="disabled" @change="handleChange">
		<template #label>
			<div class="flex items-center">
				<img v-if="currentModelIcon" :src="currentModelIcon" class="w-5 h-5 mr-2" :alt="String(selectedModel)" />
				<span>{{ currentModelLabel || selectedModel }}</span>
			</div>
		</template>
		<el-option v-for="item in modelList" :key="item.value" :label="item.label" :value="item.value">
			<template #default>
				<div class="flex items-center">
					<svg-icon :size="24" class="param-icon" name="local-llm" />
					<span class="flex flex-col min-w-0">
						<span class="truncate">{{ item.label }}</span>
						<span class="text-xs text-gray-400 truncate">{{ item.provider }} / {{ item.modelName }}</span>
					</span>
				</div>
			</template>
		</el-option>
	</el-select>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { ref, onMounted, computed, PropType } from 'vue';
import { list } from '/@/api/knowledge/aiModel';
import { ElMessage } from 'element-plus';
import { AiModelType, isChatVisionEnabled } from '/@/utils/aiModel';

// 定义模型接口
interface Model {
	id: number;
	provider?: string;
	name: string;
	modelName: string;
	icon: string;
	label?: string;
	value?: string;
	extData?: string;
}

// 定义组件属性
const props = defineProps({
	disabled: {
		type: Boolean,
		default: false,
	},
	type: {
		type: Array as PropType<AiModelType[]>,
		default: () => [AiModelType.Chat, AiModelType.Reason],
	},
	visionOnly: {
		type: Boolean,
		default: false,
	},
	// v-model绑定值
	modelValue: {
		type: [String, Number],
		required: true,
	},
});

// 定义事件
const emit = defineEmits(['update:modelValue']);

// 模型列表数据
const modelList = ref<Model[]>([]);

// 计算属性：用于双向绑定
const selectedModel = computed({
	get: () => props.modelValue,
	set: (value) => emit('update:modelValue', value),
});

// 计算当前选中模型的图标
const currentModelIcon = computed(() => {
	const currentModel = modelList.value.find((item) => item.value === selectedModel.value);
	return currentModel ? currentModel.icon : '';
});

const currentModelLabel = computed(() => modelList.value.find((item) => item.value === selectedModel.value)?.label || '');

// 获取模型列表数据
const getModelListData = async () => {
	try {
		// 调用后台API获取模型列表
		const response = await list({ modelType: props.type });
		if (response && response.data) {
			// 处理数据，添加label和value字段
			const models = props.visionOnly ? response.data.filter((item: Model) => isChatVisionEnabled(item.extData)) : response.data;
			modelList.value = models.map((item: Model) => ({
				...item,
				label: item.name || `${item.provider}:${item.modelName}`,
				value: item.name || `${item.provider}:${item.modelName}`,
			}));
		}
	} catch (error) {
		ElMessage.error(i18n.global.t('aiFlowMessages.failedToGetTheModelList'));
	}
};

// 处理模型变更
const handleChange = (val: string | number) => {
	emit('update:modelValue', val);
};

// 组件挂载时获取数据
onMounted(() => {
	getModelListData();
});
</script>
