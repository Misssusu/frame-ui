<template>
	<el-dialog :title="form.id ? $t('aiWritterUi.edit') : $t('aiWritterUi.add2')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-row :gutter="24">
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiWritterUi.templateName')" prop="name">
						<el-input v-model="form.name" :placeholder="$t('aiWritterUi.enterTemplateName')" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="$t('aiWritterUi.templateContent')" prop="content">
						<el-input v-model="form.content" :placeholder="$t('aiWritterUi.enterTemplateContent')" />
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false">{{ $t('aiWritterUi.cancel') }}</el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading">{{ $t('aiWritterUi.confirm') }}</el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiDocumentTemplateDialog">
import { i18n } from '/@/i18n';

import { trimTextFields } from '/@/utils/validate';
// ========== 1. 导入语句 ==========
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiWritter';

// ========== 2. 组件定义 ==========
// 定义组件事件
const emit = defineEmits(['refresh']);

// ========== 3. 响应式数据定义 ==========
// 基础响应式变量
const dataFormRef = ref(); // 表单引用
const visible = ref(false); // 弹窗显示状态
const loading = ref(false); // 加载状态

// 表单数据对象
const form = reactive({
	id: '', // 主键
	name: '', // 模板名称
	content: '', // 模板内容
});

// ========== 4. 字典数据处理 ==========

// ========== 5. 表单校验规则 ==========
const dataRules = ref({
	name: [
		{
			required: true,
			whitespace: true,
			get message() {
				return i18n.global.t('aiWritterUi.templateNameIsRequired');
			},
			trigger: 'blur',
		},
	],
});

// ========== 6. 方法定义 ==========
// 获取详情数据
const getAiDocumentTemplateData = async (id: string) => {
	try {
		loading.value = true;
		const { data } = await getObj({ id: id });
		// 直接将第一条数据赋值给表单
		Object.assign(form, data[0]);
	} catch (error) {
		useMessage().error(i18n.global.t('aiWritterUi.cannotLoadData'));
	} finally {
		loading.value = false;
	}
};

// 打开弹窗方法
const openDialog = (id: string) => {
	visible.value = true;
	form.id = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取AiDocumentTemplate信息
	if (id) {
		form.id = id;
		getAiDocumentTemplateData(id);
	}
};

// 提交表单方法
const onSubmit = async () => {
	trimTextFields(form, ['name']);
	loading.value = true; // 防止重复提交

	// 表单校验
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) {
		loading.value = false;
		return false;
	}

	try {
		// 根据是否有ID判断是新增还是修改
		form.id ? await putObj(form) : await addObj(form);
		useMessage().success(form.id ? i18n.global.t('aiWritterUi.updated') : i18n.global.t('aiWritterUi.added'));
		visible.value = false;
		emit('refresh'); // 通知父组件刷新列表
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// ========== 7. 对外暴露 ==========
// 暴露方法给父组件
defineExpose({
	openDialog,
});
</script>
