<template>
	<el-dialog :title="dialogTitle" v-model="visible" :close-on-click-modal="false" width="900px" destroy-on-close>
		<!-- 提示词编辑器 -->
		<el-form v-loading="loading" label-width="80px">
			<el-form-item :label="t('aiProofreading.prompt')">
				<code-editor
					v-model="promptContent"
					class="w-full"
					mode="text"
					:height="400"
					:placeholder="t('aiProofreading.enterTheAiPromptForThisDimension')"
				/>
			</el-form-item>
		</el-form>

		<!-- 操作按钮 -->
		<template #footer>
			<el-button @click="visible = false">{{ t('aiProofreading.cancel') }}</el-button>
			<el-button type="primary" @click="handleSave" :loading="saving">{{ t('aiProofreading.save') }}</el-button>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="PromptDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { useMessage } from '/@/hooks/message';
import CodeEditor from '/@/components/CodeEditor/index.vue';
import { fetchPromptBlockDetails, savePromptBlock, type PromptBlockApi } from '/@/api/knowledge/aiProofreading';

// Emits
const emit = defineEmits(['refresh']);

// 响应式数据
const visible = ref(false);
const loading = ref(false);
const saving = ref(false);

// 维度信息
const dimensionCode = ref('');
const dimensionName = ref('');

// 提示词数据
const promptBlockId = ref<string | null>(null);
const promptContent = ref('');
const blockVersion = ref<number>(0);

/**
 * 计算下一个版本号
 * @param current - 当前版本号（数字）
 * @returns 下一个版本号
 */
const calculateNextVersion = (current: number): number => {
	if (!current || current < 1) {
		return 1; // 初始版本
	}
	return current + 1;
};

// 当前版本显示（加 v 前缀）
const displayVersion = computed(() => {
	return blockVersion.value > 0 ? `v${blockVersion.value}` : t('aiProofreading.noVersion');
});

// 下一个版本号显示（加 v 前缀）
const nextVersion = computed(() => {
	const next = calculateNextVersion(blockVersion.value);
	return `v${next}`;
});

// 对话框标题（显示编码、名称、版本）
const dialogTitle = computed(() => {
	const versionStr = blockVersion.value > 0 ? ` ${displayVersion.value}` : '';
	return t('aiProofreading.editPrompt', { value0: dimensionCode.value, value1: dimensionName.value, value2: versionStr });
});

/**
 * 打开对话框
 * @param code - 维度编码
 * @param name - 维度名称
 */
const openDialog = async (code: string, name: string) => {
	visible.value = true;
	dimensionCode.value = code;
	dimensionName.value = name;

	// 重置表单
	promptBlockId.value = null;
	promptContent.value = '';
	blockVersion.value = 0;

	// 加载提示词数据
	await loadPromptBlock();
};

/**
 * 加载提示词数据
 */
const loadPromptBlock = async () => {
	loading.value = true;
	try {
		const { data } = await fetchPromptBlockDetails({
			dimensionCode: dimensionCode.value,
		});

		// 一对一关系，如果有多条取第一条
		if (data && data.length > 0) {
			const block = data[0];
			promptBlockId.value = block.id || null;
			promptContent.value = block.promptContent || '';
			blockVersion.value = block.blockVersion || 0;
		}
	} catch (error: any) {
		useMessage().error(error?.msg || t('aiProofreading.failedToLoadPrompt'));
	} finally {
		loading.value = false;
	}
};

/**
 * 保存提示词
 */
const handleSave = async () => {
	if (!promptContent.value.trim()) {
		useMessage().warning(t('aiProofreading.enterPromptText'));
		return;
	}

	saving.value = true;
	try {
		const saveData: PromptBlockApi.SaveRequest = {
			dimensionCode: dimensionCode.value,
			promptContent: promptContent.value,
			blockVersion: calculateNextVersion(blockVersion.value), // 自动递增版本号（纯数字）
			blockStatus: '1', // 默认启用
		};

		// 如果有 ID 则是更新操作
		if (promptBlockId.value) {
			saveData.id = promptBlockId.value;
		}

		await savePromptBlock(saveData);
		useMessage().success(promptBlockId.value ? t('aiProofreading.updated') : t('aiProofreading.created'));
		visible.value = false;
		emit('refresh');
	} catch (error: any) {
		useMessage().error(error?.msg || t('aiProofreading.saveFailed'));
	} finally {
		saving.value = false;
	}
};

// 暴露方法给父组件
defineExpose({
	openDialog,
});
</script>
