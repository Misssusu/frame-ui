<template>
	<el-dialog :title="$t('aiPromptTemplateUi.renderPreview')" v-model="visible" width="80%" draggable>
		<div class="flex gap-4 h-full">
			<!-- Left Panel: Parameter Input -->
			<div class="w-1/2 border shadow-sm card bg-base-100 border-base-200">
				<div class="p-6 card-body">
					<!-- Header with JSON Icon -->
					<div class="flex items-center mb-4">
						<div class="p-2 mr-2 rounded-full bg-base-200">
							<svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" style="color: var(--el-color-primary)" viewBox="0 0 20 20" fill="currentColor">
								<path
									fill-rule="evenodd"
									d="M12.316 3.051a1 1 0 01.633 1.265l-4 12a1 1 0 11-1.898-.632l4-12a1 1 0 011.265-.633zM5.707 6.293a1 1 0 010 1.414L3.414 10l2.293 2.293a1 1 0 11-1.414 1.414l-3-3a1 1 0 010-1.414l3-3a1 1 0 011.414 0zm8.586 0a1 1 0 011.414 0l3 3a1 1 0 010 1.414l-3 3a1 1 0 11-1.414-1.414L16.586 10l-2.293-2.293a1 1 0 010-1.414z"
									clip-rule="evenodd"
								/>
							</svg>
						</div>
						<h2 class="text-lg font-medium card-title text-slate-700">{{ $t('aiPromptTemplateUi.renderParametersJSON') }}</h2>
					</div>

					<!-- DaisyUI Button with Icon -->
					<button class="mb-4 normal-case btn btn-outline btn-sm" @click="fillExample">
						<svg xmlns="http://www.w3.org/2000/svg" class="mr-1 w-4 h-4" viewBox="0 0 20 20" fill="currentColor">
							<path d="M9 2a1 1 0 000 2h2a1 1 0 100-2H9z" />
							<path
								fill-rule="evenodd"
								d="M4 5a2 2 0 012-2 3 3 0 003 3h2a3 3 0 003-3 2 2 0 012 2v11a2 2 0 01-2 2H6a2 2 0 01-2-2V5zm3 4a1 1 0 000 2h.01a1 1 0 100-2H7zm3 0a1 1 0 000 2h3a1 1 0 100-2h-3zm-3 4a1 1 0 100 2h.01a1 1 0 100-2H7zm3 0a1 1 0 100 2h3a1 1 0 100-2h-3z"
								clip-rule="evenodd"
							/></svg
						>{{ $t('aiPromptTemplateUi.useExampleParameters') }}
					</button>

					<!-- JSON Editor with Border -->
					<div class="border rounded-lg border-base-300">
						<json-editor v-if="visible" v-model="paramsJson" />
					</div>
				</div>
			</div>

			<!-- Right Panel: Render Result -->
			<div class="w-1/2 border shadow-sm card bg-base-100 border-base-200">
				<div class="p-6 card-body">
					<!-- Header with Results Icon -->
					<div class="flex items-center mb-4">
						<div class="p-2 mr-2 rounded-full bg-base-200">
							<svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" style="color: var(--el-color-primary)" viewBox="0 0 20 20" fill="currentColor">
								<path
									fill-rule="evenodd"
									d="M6.267 3.455a3.066 3.066 0 001.745-.723 3.066 3.066 0 013.976 0 3.066 3.066 0 001.745.723 3.066 3.066 0 012.812 2.812c.051.643.304 1.254.723 1.745a3.066 3.066 0 010 3.976 3.066 3.066 0 00-.723 1.745 3.066 3.066 0 01-2.812 2.812 3.066 3.066 0 00-1.745.723 3.066 3.066 0 01-3.976 0 3.066 3.066 0 00-1.745-.723 3.066 3.066 0 01-2.812-2.812 3.066 3.066 0 00-.723-1.745 3.066 3.066 0 010-3.976 3.066 3.066 0 00.723-1.745 3.066 3.066 0 012.812-2.812zm7.44 5.252a1 1 0 00-1.414-1.414L9 10.586 7.707 9.293a1 1 0 00-1.414 1.414l2 2a1 1 0 001.414 0l4-4z"
									clip-rule="evenodd"
								/>
							</svg>
						</div>
						<h2 class="text-lg font-medium card-title text-slate-700">{{ $t('aiPromptTemplateUi.renderResult') }}</h2>
					</div>

					<!-- Render Button with Loading State -->
					<button
						class="mb-4 text-white normal-case btn btn-block bg-primary-light-3 border-primary"
						@click="handlePreview"
						:disabled="loading"
						:class="{ 'hover:bg-opacity-90': !loading }"
					>
						<span v-if="loading" class="inline-flex items-center">
							<svg class="mr-2 w-4 h-4 animate-spin" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor">
								<circle cx="12" cy="12" r="10" stroke-width="4" stroke-opacity=".3" />
								<path d="M12 2a10 10 0 0110 10" stroke-width="4" stroke-linecap="round" /></svg
							>{{ $t('aiPromptTemplateUi.rendering') }}</span
						>
						<span v-else class="inline-flex items-center">
							<svg xmlns="http://www.w3.org/2000/svg" class="mr-1 w-5 h-5" viewBox="0 0 20 20" fill="currentColor">
								<path
									fill-rule="evenodd"
									d="M10 18a8 8 0 100-16 8 8 0 000 16zM9.555 7.168A1 1 0 008 8v4a1 1 0 001.555.832l3-2a1 1 0 000-1.664l-3-2z"
									clip-rule="evenodd"
								/></svg
							>{{ $t('aiPromptTemplateUi.startRendering') }}</span
						>
					</button>

					<!-- Textarea with Enhanced Styling -->
					<el-input
						v-model="renderResult"
						type="textarea"
						:rows="18"
						readonly
						:placeholder="$t('aiPromptTemplateUi.clickStartRenderingToViewTheResult')"
					/>
				</div>
			</div>
		</div>

		<template #footer>
			<div class="flex gap-2 justify-center">
				<button class="normal-case btn btn-outline" @click="visible = false">
					<svg xmlns="http://www.w3.org/2000/svg" class="mr-1 w-4 h-4" viewBox="0 0 20 20" fill="currentColor">
						<path
							fill-rule="evenodd"
							d="M4.293 4.293a1 1 0 011.414 0L10 8.586l4.293-4.293a1 1 0 111.414 1.414L11.414 10l4.293 4.293a1 1 0 01-1.414 1.414L10 11.414l-4.293 4.293a1 1 0 01-1.414-1.414L9.586 10 5.293 5.707a1 1 0 010-1.414z"
							clip-rule="evenodd"
						/></svg
					>{{ $t('aiPromptTemplateUi.close') }}
				</button>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiPromptTemplatePreview">
import { i18n } from '/@/i18n';

// @ts-ignore
import JsonEditor from '@axolo/json-editor-vue';
import { useMessage } from '/@/hooks/message';
import { preview } from '/@/api/knowledge/aiPromptTemplate';

// 定义变量
const visible = ref(false);
const loading = ref(false);
const currentTemplate = ref({}) as any;
const paramsJson = ref('');
const renderResult = ref('');

// 示例参数
const exampleParams = {
	systemTime: '2025-12-13 15:30:00',
	userName: '张三',
	question: '如何使用AI提示词？',
};

// 打开对话框
const openDialog = (row: any) => {
	visible.value = true;
	currentTemplate.value = row;
	renderResult.value = '';
	// 默认填充示例参数
	paramsJson.value = JSON.stringify(exampleParams, null, 2);
};

// 填充示例参数
const fillExample = () => {
	paramsJson.value = JSON.stringify(exampleParams, null, 2);
};

// 预览渲染
const handlePreview = async () => {
	// 验证参数JSON
	let params = {};
	try {
		params = JSON.parse(paramsJson.value || '{}');
	} catch (err) {
		useMessage().error(i18n.global.t('aiPromptTemplateUi.invalidJSONParameterFormat'));
		return;
	}

	loading.value = true;
	try {
		const { data } = await preview({
			content: currentTemplate.value.content,
			templateType: currentTemplate.value.templateType,
			params,
		});
		renderResult.value = data || '';
		useMessage().success(i18n.global.t('aiPromptTemplateUi.rendered'));
	} catch (err: any) {
		useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.cannotRender'));
		renderResult.value = i18n.global.t('aiPromptTemplateUi.cannotRenderP0', { p0: err.msg || i18n.global.t('aiChatUi.unknownError') });
	} finally {
		loading.value = false;
	}
};

// 暴露方法
defineExpose({
	openDialog,
});
</script>

<style scoped>
/* Styles now handled by Tailwind CSS and DaisyUI utility classes */
</style>
