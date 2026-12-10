<template>
	<el-dialog :title="$t('aiPromptTemplateUi.versionComparison')" v-model="visible" width="90%" draggable>
		<el-row :gutter="20" class="mb-4">
			<el-col :span="12">
				<el-select v-model="leftVersion" :placeholder="$t('aiPromptTemplateUi.selectOldVersion')" style="width: 100%">
					<el-option
						v-for="item in props.historyList"
						:key="item.version"
						:label="$t('aiPromptTemplateUi.versionOption', { version: item.version, time: item.createTime })"
						:value="item.version"
					/>
				</el-select>
			</el-col>
			<el-col :span="12">
				<el-select v-model="rightVersion" :placeholder="$t('aiPromptTemplateUi.selectNewVersion')" style="width: 100%">
					<el-option :label="$t('aiPromptTemplateUi.currentVersion')" :value="props.currentTemplate.version" />
					<el-option
						v-for="item in props.historyList"
						:key="item.version"
						:label="$t('aiPromptTemplateUi.versionOption', { version: item.version, time: item.createTime })"
						:value="item.version"
					/>
				</el-select>
			</el-col>
		</el-row>

		<!-- Diff 对比视图 -->
		<Diff :prev="leftContent" :current="rightContent" :folding="false" language="plaintext" mode="split" :virtual-scroll="{ height: 500 }" />

		<!-- 统计信息 -->
		<div class="mt-4 diff-stats">
			<el-tag type="info">{{ $t('aiPromptTemplateUi.leftVersionLabel', { value: leftVersion }) }}</el-tag>
			<el-tag type="success" class="ml-2">{{ $t('aiPromptTemplateUi.rightVersionLabel', { value: rightVersion }) }}</el-tag>
		</div>
	</el-dialog>
</template>

<script setup lang="ts" name="AiPromptTemplateDiff">
import { Diff } from 'vue-diff';
import 'vue-diff/dist/index.css';

const props = defineProps<{
	historyList: any[];
	currentTemplate: any;
}>();

// 定义变量
const visible = ref(false);
const leftVersion = ref<number>();
const rightVersion = ref<number>();

// 根据选择的版本获取内容
const leftContent = computed(() => {
	const item = props.historyList.find((h) => h.version === leftVersion.value);
	return item?.content || '';
});

const rightContent = computed(() => {
	// 如果是当前版本，从 currentTemplate 获取
	if (rightVersion.value === props.currentTemplate.version) {
		return props.currentTemplate.content || '';
	}
	// 否则从历史列表获取
	const item = props.historyList.find((h) => h.version === rightVersion.value);
	return item?.content || '';
});

// 打开对话框
const openDialog = (oldVersion?: number) => {
	// 默认对比：选中版本 vs 当前版本
	leftVersion.value = oldVersion || props.historyList[0]?.version;
	rightVersion.value = props.currentTemplate.version;
	visible.value = true;
};

// 暴露方法
defineExpose({
	openDialog,
});
</script>

<style scoped>
.diff-stats {
	display: flex;
	align-items: center;
}
</style>
