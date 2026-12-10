<template>
	<el-dialog
		:title="form.id ? $t('aiPromptTemplateUi.editPromptTemplate') : $t('aiPromptTemplateUi.addPromptTemplate')"
		v-model="visible"
		:close-on-click-modal="false"
		draggable
		width="70%"
	>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="100px" v-loading="loading">
			<el-row :gutter="20">
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.code')" prop="code">
						<el-input v-model="form.code" :placeholder="$t('aiPromptTemplateUi.forExampleKnowledgeSystemSt')" :disabled="!!form.id" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.name')" prop="name">
						<el-input v-model="form.name" :placeholder="$t('aiPromptTemplateUi.forExampleKnowledgeBaseSystemPrompt')" />
					</el-form-item>
				</el-col>
			</el-row>

			<el-row :gutter="20">
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.category')" prop="category">
						<el-select v-model="form.category" :placeholder="$t('aiPromptTemplateUi.selectCategory')" class="w100">
							<el-option label="RAG" value="RAG" />
							<el-option label="SQL" value="SQL" />
							<el-option label="OCR" value="OCR" />
							<el-option label="MCP" value="MCP" />
							<el-option label="PPT" value="PPT" />
							<el-option :label="$t('aiPromptTemplateUi.other')" value="OTHER" />
						</el-select>
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.templateType')" prop="templateType">
						<el-select v-model="form.templateType" :placeholder="$t('aiPromptTemplateUi.selectTemplateType')" class="w100">
							<el-option label="FreeMarker" value="FREEMARKER" />
							<el-option label="StringTemplate" value="STRING_TEMPLATE" />
						</el-select>
					</el-form-item>
				</el-col>
			</el-row>

			<el-row :gutter="20">
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.builtIn')" prop="systemFlag">
						<el-radio-group v-model="form.systemFlag">
							<el-radio value="0" border>{{ $t('aiPromptTemplateUi.no') }}</el-radio>
							<el-radio value="1" border>{{ $t('aiPromptTemplateUi.yes') }}</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiPromptTemplateUi.status')" prop="status">
						<el-radio-group v-model="form.status">
							<el-radio value="1" border>{{ $t('aiPromptTemplateUi.enable') }}</el-radio>
							<el-radio value="0" border>{{ $t('aiPromptTemplateUi.disable') }}</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
			</el-row>

			<el-form-item :label="$t('aiPromptTemplateUi.description')" prop="description" class="mb20">
				<el-input v-model="form.description" type="textarea" :rows="2" :placeholder="$t('aiPromptTemplateUi.enterADescription')" />
			</el-form-item>

			<el-form-item :label="$t('aiPromptTemplateUi.changeDescription')" prop="changeDescription" v-if="form.id" class="mb20">
				<el-input v-model="form.changeDescription" :placeholder="$t('aiPromptTemplateUi.describeThisChangeRequired')" />
			</el-form-item>

			<el-form-item :label="$t('aiPromptTemplateUi.templateContent')" prop="content">
				<code-editor v-model="form.content" :height="'400px'" class="w-full" mode="velocity" />
			</el-form-item>
		</el-form>

		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false">{{ $t('aiPromptTemplateUi.cancel') }}</el-button>
				<el-button type="primary" @click="onSubmit" :loading="loading">{{ $t('aiPromptTemplateUi.confirm') }}</el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiPromptTemplateDialog">
import { i18n } from '/@/i18n';

import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj, validateCode, validateName } from '/@/api/knowledge/aiPromptTemplate';
import CodeEditor from '/@/components/CodeEditor/index.vue';

const emit = defineEmits(['refresh']);

// 定义变量
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);

// 提交表单数据
const form = reactive({
	id: '',
	code: '',
	name: '',
	category: '',
	templateType: 'FREEMARKER',
	description: '',
	content: '',
	status: '1',
	systemFlag: '0',
	changeDescription: '',
});

// 原始值（用于编辑时比对）
const originalValues = reactive({
	code: '',
	name: '',
});

// 定义校验规则
const dataRules = ref({
	code: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiPromptTemplateUi.enterACode');
			},
			trigger: 'blur',
		},
		{
			validator: (rule: any, value: any, callback: any) => {
				validateCode(rule, value, callback, !!form.id, originalValues.code);
			},
			trigger: 'blur',
		},
	],
	name: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiPromptTemplateUi.enterAName');
			},
			trigger: 'blur',
		},
		{
			validator: (rule: any, value: any, callback: any) => {
				validateName(rule, value, callback, !!form.id, originalValues.name);
			},
			trigger: 'blur',
		},
	],
	content: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiPromptTemplateUi.enterTemplateContent');
			},
			trigger: 'blur',
		},
	],
	templateType: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiPromptTemplateUi.selectTemplateType');
			},
			trigger: 'change',
		},
	],
	changeDescription: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiPromptTemplateUi.describeThisChange');
			},
			trigger: 'blur',
		},
	],
});

// 打开弹窗
const openDialog = (id?: string) => {
	visible.value = true;
	form.id = '';
	form.changeDescription = '';

	// 清空原始值
	originalValues.code = '';
	originalValues.name = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
		// 设置默认值
		form.templateType = 'FREEMARKER';
		form.status = '1';
		form.systemFlag = '0';
	});

	// 获取详情
	if (id) {
		form.id = id;
		getData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => false);
	if (!valid) return;

	try {
		loading.value = true;
		await (form.id ? putObj(form) : addObj(form));
		useMessage().success(form.id ? i18n.global.t('aiPromptTemplateUi.updated') : i18n.global.t('aiPromptTemplateUi.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.operationFailed'));
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getData = async (id: string) => {
	const { data } = await getObj(id);
	Object.assign(form, data[0]);

	// 保存原始值
	originalValues.code = form.code;
	originalValues.name = form.name;
};

// 暴露方法
defineExpose({
	openDialog,
});
</script>
