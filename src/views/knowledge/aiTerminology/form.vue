<template>
	<el-drawer
		v-model="visible"
		:title="form.termId ? t('knowledgeAiTerminology.editTerm') : t('knowledgeAiTerminology.createTerm')"
		direction="rtl"
		size="30%"
		:before-close="handleClose"
		destroy-on-close
	>
		<!-- 表单内容 -->
		<div class="h-full overflow-auto px-4 py-2">
			<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
				<el-form-item :label="t('knowledgeAiTerminology.termName')" prop="word">
					<el-input v-model="form.word" :placeholder="t('knowledgeAiTerminology.enterATermName')" />
				</el-form-item>

				<el-form-item :label="t('knowledgeAiTerminology.termDescription')" prop="description">
					<el-input v-model="form.description" type="textarea" :rows="4" :placeholder="t('knowledgeAiTerminology.enterATermDescription')" />
				</el-form-item>

				<el-form-item :label="t('knowledgeAiTerminology.synonyms')" prop="synonyms">
					<div class="w-full">
						<!-- 同义词列表 -->
						<div v-if="synonymsList.length > 0" class="mb-4">
							<div v-for="(synonym, index) in synonymsList" :key="index" class="flex items-center gap-2 mb-2 p-2 bg-gray-50 rounded-md">
								<el-input v-model="synonymsList[index]" :placeholder="t('knowledgeAiTerminology.enterASynonym')" />
								<el-button @click="removeSynonym(index)" type="danger" size="small" icon="Delete" circle />
							</div>
						</div>

						<!-- 添加同义词按钮 -->
						<el-button
							@click="addSynonym"
							type="primary"
							size="small"
							icon="Plus"
							class="w-full border-dashed hover:border-solid transition-all duration-200 bg-gradient-to-r from-blue-50 to-indigo-50 hover:from-blue-100 hover:to-indigo-100 text-blue-600 border-blue-300 hover:shadow-md"
							plain
						>
							{{ t('knowledgeAiTerminology.addSynonym') }}
						</el-button>
					</div>
				</el-form-item>
			</el-form>
		</div>

		<!-- 使用抽屉的 footer 插槽 -->
		<template #footer>
			<div class="flex justify-end gap-3">
				<el-button @click="handleClose"> {{ t('knowledgeAiTerminology.cancel') }} </el-button>
				<el-button type="primary" @click="onSubmit" :loading="loading">
					{{ form.termId ? t('knowledgeAiTerminology.update') : t('knowledgeAiTerminology.save') }}
				</el-button>
			</div>
		</template>
	</el-drawer>
</template>

<script setup lang="ts" name="AiTerminologyDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

// ========== 1. 导入语句 ==========
import { useDict } from '/@/hooks/dict';
import { rule } from '/@/utils/validate';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj, validateExist } from '/@/api/knowledge/aiTerminology';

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
	termId: '', // 主键
	pid: '', // 所属术语
	word: '', // 词语
	description: '', // 描述
});

// 同义词列表
const synonymsList = ref<string[]>([]);

// ========== 4. 字典数据处理 ==========

// ========== 5. 表单校验规则 ==========
const dataRules = computed(() => ({
	word: [
		{ required: true, whitespace: true, message: t('knowledgeAiTerminology.enterATermName'), trigger: 'blur' },
		{ min: 1, max: 100, message: t('knowledgeAiTerminology.theTermNameMustContain1100Characters'), trigger: 'blur' },
	],
	description: [
		{ required: true, whitespace: true, message: t('knowledgeAiTerminology.enterATermDescription'), trigger: 'blur' },
		{ min: 1, max: 500, message: t('knowledgeAiTerminology.theTermDescriptionMustContain1500Characters'), trigger: 'blur' },
	],
}));

// ========== 6. 方法定义 ==========
// 抽屉关闭处理
const handleClose = () => {
	visible.value = false;
	resetForm();
};

// 重置表单
const resetForm = () => {
	form.termId = '';
	form.pid = '';
	form.word = '';
	form.description = '';
	synonymsList.value = [];
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});
};

// 添加同义词
const addSynonym = () => {
	synonymsList.value.push('');
};

// 删除同义词
const removeSynonym = (index: number) => {
	synonymsList.value.splice(index, 1);
};

// 获取详情数据
const getAiTerminologyData = async (id: string) => {
	try {
		loading.value = true;
		const { data } = await getObj({ termId: id });
		// 直接将第一条数据赋值给表单
		Object.assign(form, data);

		// 如果有同义词数据，解析并设置
		if (data.synonymsList) {
			synonymsList.value = data.synonymsList;
		}
	} catch (error) {
		useMessage().error(t('knowledgeAiTerminology.cannotLoadData'));
	} finally {
		loading.value = false;
	}
};

// 打开抽屉方法
const openDialog = (id: string) => {
	visible.value = true;
	resetForm();

	// 获取AiTerminology信息
	if (id) {
		form.termId = id;
		getAiTerminologyData(id);
	}
};

// 提交表单方法
const onSubmit = async () => {
	loading.value = true; // 防止重复提交

	// 表单校验
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) {
		loading.value = false;
		return false;
	}

	try {
		// 准备提交数据，包含同义词
		const submitData = {
			...form,
			synonymsList: synonymsList.value, // 将同义词数组转为逗号分隔的字符串
		};

		// 根据是否有ID判断是新增还是修改
		form.termId ? await putObj(submitData) : await addObj(submitData);
		useMessage().success(form.termId ? t('knowledgeAiTerminology.changesSaved') : t('knowledgeAiTerminology.added'));
		handleClose();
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
