<template>
	<el-dialog
		:title="form.dataId ? t('knowledgeAiData.edit') : t('knowledgeAiData.add')"
		v-model="visible"
		:close-on-click-modal="false"
		:width="600"
		draggable
	>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-form-item :label="t('knowledgeAiData.name')" prop="datasetName">
				<el-input v-model="form.datasetName" :placeholder="t('knowledgeAiData.enterTheDatasetName')" />
			</el-form-item>

			<el-form-item prop="description">
				<template #label>
					{{ t('knowledgeAiData.description') }} <tip :content="t('knowledgeAiData.enterAClearDescriptionSoTheModelCanDistinguishThisDatasetFrom')" />
				</template>
				<el-input type="textarea" :rows="4" v-model="form.description" :placeholder="t('knowledgeAiData.enterTheDatasetDescription')" />
			</el-form-item>

			<el-form-item :label="t('knowledgeAiData.dataSource')" prop="dsName">
				<el-select v-model="form.dsName" :placeholder="t('knowledgeAiData.selectADataSource')" @change="handleDsNameChange">
					<el-option v-for="ds in datasourceList" :key="ds" :label="ds" :value="ds"></el-option>
				</el-select>
			</el-form-item>

			<el-form-item :label="t('knowledgeAiData.dataTable')" prop="tableName">
				<el-select
					v-model="form.tableName"
					:placeholder="t('knowledgeAiData.selectTablesOrViews')"
					multiple
					filterable
					collapse-tags
					collapse-tags-tooltip
					:max-collapse-tags="3"
					style="width: 100%"
				>
					<el-option v-for="table in tableList" :key="table.tableName" :label="table.tableName" :value="table.tableName">
						<div class="flex items-center justify-between gap-3">
							<span>{{ table.tableName }}</span>
							<el-tag size="small" :type="table.objectType === 'VIEW' ? 'primary' : 'info'">{{
								table.objectType === 'VIEW' ? t('knowledgeAiData.view') : t('knowledgeAiData.table')
							}}</el-tag>
						</div>
					</el-option>
				</el-select>
			</el-form-item>

			<!-- 专业术语 -->
			<el-form-item :label="t('knowledgeAiData.terminology')" prop="terminologyIds">
				<el-select
					v-model="form.terminologyIds"
					:placeholder="t('knowledgeAiData.selectTerminology')"
					multiple
					filterable
					collapse-tags
					collapse-tags-tooltip
					:max-collapse-tags="3"
					style="width: 100%"
					:loading="terminologyLoading"
					remote
					:remote-method="searchTerminologies"
					:clearable="true"
				>
					<el-option v-for="terminology in terminologyList" :key="terminology.termId" :label="terminology.word" :value="terminology.termId">
						<span>{{ terminology.word }}</span>
						<span style="float: right; color: #8492a6; font-size: 13px">{{ terminology.description }}</span>
					</el-option>
				</el-select>
			</el-form-item>

			<el-form-item :label="t('knowledgeAiData.learningStatus')" prop="learningStatus">
				<el-radio-group v-model="form.learningStatus">
					<el-radio :value="item.value" v-for="(item, index) in yes_no_type" border :key="index">{{ item.label }} </el-radio>
				</el-radio-group>
			</el-form-item>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeAiData.cancel') }} </el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading"> {{ t('knowledgeAiData.confirm') }} </el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiDataDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiData';
import { getDatasourceList } from '/@/api/knowledge/aiDatasource';
import { listTables } from '/@/api/knowledge/aiDataTable';
import { fetchListAll } from '/@/api/knowledge/aiTerminology';
const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典
const { yes_no_type } = useDict('yes_no_type');
// 数据源列表
const datasourceList = ref<string[]>([]);
// 数据表列表
const tableList = ref<{ tableName: string; objectType?: 'TABLE' | 'VIEW' }[]>([]);
// 专业术语列表
const terminologyList = ref<any[]>([]);
const terminologyLoading = ref(false);

// 提交表单数据
const form = reactive({
	dataId: '',
	datasetName: '',
	description: '',
	datasetType: '',
	dsName: '',
	learningStatus: '0',
	tableName: [],
	terminologyIds: [],
});

// 定义校验规则
const dataRules = computed(() => ({
	datasetName: [
		{ required: true, message: t('knowledgeAiData.theDatasetNameIsRequired'), trigger: 'blur' },
		{ max: 20, message: t('knowledgeAiData.theDatasetNameCannotExceed20Characters'), trigger: 'blur' },
	],
	description: [
		{ required: true, message: t('knowledgeAiData.theDatasetDescriptionIsRequired'), trigger: 'blur' },
		{ max: 200, message: t('knowledgeAiData.theDatasetDescriptionCannotExceed200Characters'), trigger: 'blur' },
	],
	dsName: [{ required: true, message: t('knowledgeAiData.aDataSourceIsRequired'), trigger: 'blur' }],
	tableName: [{ required: true, message: t('knowledgeAiData.aDataTableIsRequired'), trigger: 'blur' }],
	learningStatus: [{ required: true, message: t('knowledgeAiData.theLearningStatusIsRequired'), trigger: 'blur' }],
}));

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.dataId = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 加载数据源列表
	loadDatasourceList();
	// 加载专业术语列表
	loadTerminologyList();

	// 获取aiData信息
	if (id) {
		form.dataId = id;
		getaiDataData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.dataId ? await putObj(form) : await addObj(form);
		useMessage().success(form.dataId ? t('knowledgeAiData.changesSaved') : t('knowledgeAiData.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getaiDataData = (id: string) => {
	// 获取数据
	loading.value = true;
	getObj(id)
		.then((res: any) => {
			Object.assign(form, res.data);
			if (form.dsName) {
				loadTableList(form.dsName);
			}
		})
		.finally(() => {
			loading.value = false;
		});
};

// 加载数据源列表
const loadDatasourceList = async () => {
	try {
		const { data } = await getDatasourceList();
		datasourceList.value = data?.map((item: any) => item.name) || [];
	} catch (error) {
		useMessage().error(t('knowledgeAiData.cannotLoadDataSources'));
	}
};

// 加载数据表列表
const loadTableList = async (dsName: string) => {
	if (!dsName) return;

	try {
		const { data } = await listTables(dsName);
		tableList.value = data || [];
	} catch (error) {
		useMessage().error(t('knowledgeAiData.cannotLoadDataTables'));
	}
};

// 数据源变更处理
const handleDsNameChange = (value: string) => {
	form.tableName = []; // 清空表名
	loadTableList(value);
};

// 加载专业术语列表
const loadTerminologyList = async (keyword?: string) => {
	try {
		terminologyLoading.value = true;
		const { data } = await fetchListAll({
			word: keyword,
		});
		terminologyList.value = data || [];
	} catch (error) {
		useMessage().error(t('knowledgeAiData.cannotLoadTerminology'));
	} finally {
		terminologyLoading.value = false;
	}
};

// 搜索专业术语
const searchTerminologies = (keyword: string) => {
	if (keyword) {
		loadTerminologyList(keyword);
	} else {
		loadTerminologyList();
	}
};

// 暴露变量
defineExpose({
	openDialog,
});
</script>
