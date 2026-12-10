<template>
	<el-dialog :title="form.mcpId ? t('aiMcpConfigUi.edit') : t('aiMcpConfigUi.add')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="100px" v-loading="loading">
			<el-row :gutter="24">
				<el-col :span="24" class="mb20">
					<el-form-item prop="name">
						<template #label> {{ t('aiMcpConfigUi.serviceName') }}<tip :content="t('aiMcpConfigUi.mustMatchTheMcpServerName')" /> </template>
						<el-input v-model="form.name" :placeholder="t('aiMcpConfigUi.enterAServerName')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20">
					<el-form-item :label="t('aiMcpConfigUi.description')" prop="description">
						<el-input type="textarea" :rows="3" v-model="form.description" :placeholder="t('aiMcpConfigUi.enterADescription')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20">
					<el-form-item :label="t('aiMcpConfigUi.type')" prop="mcpType">
						<el-radio-group v-model="form.mcpType">
							<el-radio value="STEAMABLE" border>Streamable HTTP</el-radio>
							<el-radio value="STDIO" border>STDIO</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.mcpType === 'STDIO'">
					<el-form-item prop="command">
						<template #label> {{ t('aiMcpConfigUi.command') }}<tip :content="t('aiMcpConfigUi.theCommandMustBeInstalledOnTheServer')" /> </template>
						<el-select v-model="form.command" filterable allow-create default-first-option :placeholder="t('aiMcpConfigUi.selectOrEnterACommand')">
							<el-option key="uvx" label="uvx" value="uvx" />
							<el-option key="npx" label="npx" value="npx" />
							<el-option key="java" label="java" value="java" />
							<el-option key="docker" label="docker" value="docker" />
						</el-select>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.mcpType === 'STEAMABLE'">
					<el-form-item prop="sseUrl">
						<template #label>{{ t('aiMcpConfigUi.serviceUrl') }}</template>
						<el-input type="textarea" :rows="3" v-model="form.sseUrl" :placeholder="t('aiMcpConfigUi.enterTheMcpServiceUrlUseMcpForStreamable')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.mcpType === 'STDIO'">
					<el-form-item prop="parameters">
						<template #label> {{ t('aiMcpConfigUi.arguments') }} <tip :content="t('aiMcpConfigUi.enterOneArgumentPerLine')" /> </template>
						<code-editor v-model="form.parameters" mode="velocity" class="w-full" height="100"></code-editor>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.mcpType === 'STDIO'">
					<el-form-item prop="environmentVariables">
						<template #label>
							{{ t('aiMcpConfigUi.environmentVariables') }} <tip :content="t('aiMcpConfigUi.enterOneVariablePerLineInKeyValueFormat')" />
						</template>
						<code-editor v-model="form.environmentVariables" mode="velocity" class="w-full" height="100"></code-editor>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.mcpType === 'STEAMABLE'">
					<el-form-item prop="environmentVariables">
						<template #label
							>{{ t('aiMcpConfigUi.requestHeaders') }} <tip :content="t('aiMcpConfigUi.enterOneHeaderPerLineInKeyValueFormat')" />
						</template>
						<code-editor v-model="form.environmentVariables" mode="velocity" class="w-full" height="100"></code-editor>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20">
					<el-form-item :label="t('aiMcpConfigUi.enable')" prop="mcpEnabled">
						<el-radio-group v-model="form.mcpEnabled">
							<el-radio :value="item.value" v-for="(item, index) in yes_no_type" border :key="index">{{ item.label }} </el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false">{{ t('aiMcpConfigUi.cancel') }}</el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading">{{ t('aiMcpConfigUi.confirm') }}</el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiMcpConfigDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiMcpConfig';
const emit = defineEmits(['refresh']);
const CodeEditor = defineAsyncComponent(() => import('/@/components/CodeEditor/index.vue'));

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典
const { yes_no_type } = useDict('yes_no_type');

// 提交表单数据
const form = reactive({
	mcpId: '',
	name: '',
	description: '',
	mcpType: 'STEAMABLE',
	command: 'uvx',
	sseUrl: undefined as string | undefined,
	parameters: '',
	environmentVariables: undefined as string | undefined,
	mcpEnabled: '1',
});

// 定义校验规则
const dataRules = ref({
	name: [
		{
			required: true,
			get message() {
				return t('aiMcpConfigUi.serverNameIsRequired');
			},
			trigger: 'blur',
		},
		{
			max: 100,
			get message() {
				return t('aiMcpConfigUi.serverNameCannotExceed100Characters');
			},
			trigger: 'blur',
		},
	],
	mcpType: [
		{
			required: true,
			get message() {
				return t('aiMcpConfigUi.typeStreamableHttpOrStdioIsRequired');
			},
			trigger: 'blur',
		},
	],
	command: [
		{
			required: true,
			get message() {
				return t('aiMcpConfigUi.commandIsRequired');
			},
			trigger: 'blur',
		},
	],
	sseUrl: [
		{
			required: true,
			get message() {
				return t('aiMcpConfigUi.mcpServiceUrlIsRequired');
			},
			trigger: 'blur',
		},
	],
	mcpEnabled: [
		{
			required: true,
			get message() {
				return t('aiMcpConfigUi.enabledStatus1Enabled0DisabledIsRequired');
			},
			trigger: 'blur',
		},
	],
});

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.mcpId = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aiMcpConfig信息
	if (id) {
		form.mcpId = id;
		getaiMcpConfigData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.environmentVariables = form.environmentVariables?.includes('***') ? undefined : form.environmentVariables;
		form.sseUrl = form.sseUrl?.includes('***') ? undefined : form.sseUrl;
		form.mcpId ? await putObj(form) : await addObj(form);
		useMessage().success(form.mcpId ? t('aiMcpConfigUi.changesSaved') : t('aiMcpConfigUi.addedSuccessfully'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getaiMcpConfigData = (id: string) => {
	// 获取数据
	loading.value = true;
	getObj(id)
		.then((res: any) => {
			Object.assign(form, res.data);
		})
		.finally(() => {
			loading.value = false;
		});
};

// 暴露变量
defineExpose({
	openDialog,
});
</script>
