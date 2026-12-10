<template>
	<el-dialog
		:title="form.dimensionId ? t('aiProofreading.editDimension') : t('aiProofreading.addDimension')"
		v-model="visible"
		:close-on-click-modal="false"
		draggable
		width="800px"
	>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="100px" v-loading="loading">
			<el-row :gutter="24">
				<el-col :span="24" class="mb20">
					<el-form-item :label="t('aiProofreading.parentDimension')" prop="parentCode">
						<el-tree-select
							v-model="form.parentCode"
							:data="parentTreeData"
							:props="{ label: 'name', value: 'code', children: 'children' }"
							check-strictly
							clearable
							:placeholder="t('aiProofreading.selectAParentDimensionLeaveEmptyForARoot')"
							style="width: 100%"
							:render-after-expand="false"
						/>
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiProofreading.dimensionName')" prop="name">
						<el-input v-model="form.name" :placeholder="t('aiProofreading.enterADimensionName2')" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiProofreading.dimensionCode')" prop="code">
						<el-input v-model="form.code" :placeholder="t('aiProofreading.enterADimensionCode2')" />
					</el-form-item>
				</el-col>
				<el-col :span="24" class="mb20">
					<el-form-item :label="t('aiProofreading.description')" prop="description">
						<el-input v-model="form.description" type="textarea" :rows="3" :placeholder="t('aiProofreading.enterADimensionDescription')" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiProofreading.category')" prop="category">
						<el-input v-model="form.category" :placeholder="t('aiProofreading.enterACategoryIdentifier')" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiProofreading.sort')" prop="sortOrder">
						<el-input-number v-model="form.sortOrder" :min="0" :max="9999" :placeholder="t('aiProofreading.sortOrder')" style="width: 100%" />
					</el-form-item>
				</el-col>
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiProofreading.enable')" prop="defaultEnabled">
						<el-radio-group v-model="form.defaultEnabled">
							<el-radio :value="1" border>{{ t('aiProofreading.yes') }}</el-radio>
							<el-radio :value="0" border>{{ t('aiProofreading.no') }}</el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false">{{ t('aiProofreading.cancel2') }}</el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading">{{ t('aiProofreading.confirm') }}</el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="DimensionDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { useMessage } from '/@/hooks/message';
import { getDimensionDetails, addDimension, updateDimension, type AiProofreadingApi } from '/@/api/knowledge/aiProofreading';

// Props
const props = defineProps<{
	treeData: AiProofreadingApi.DimensionNode[];
}>();

// Emits
const emit = defineEmits(['refresh']);

// 响应式数据
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);

// 表单数据
const form = reactive({
	dimensionId: null as string | null,
	parentCode: null as string | null,
	name: '',
	code: '',
	description: '',
	category: '',
	sortOrder: 0,
	defaultEnabled: 1,
});

// 保存原始编码，用于编辑时的去重校验
const originalCode = ref<string>('');

// 上级维度树（排除当前编辑节点及其子节点）
const parentTreeData = computed(() => {
	if (!form.dimensionId) {
		return props.treeData;
	}
	// 编辑时，需要排除自身及子节点
	const currentNode = findNodeByDimensionId(props.treeData, form.dimensionId);
	if (!currentNode) return props.treeData;
	return filterSelfAndChildren(props.treeData, currentNode.code);
});

// Helper function to find node by dimensionId (Snowflake ID string)
const findNodeByDimensionId = (nodes: AiProofreadingApi.DimensionNode[], dimensionId: string): AiProofreadingApi.DimensionNode | null => {
	for (const node of nodes) {
		if (node.dimensionId === dimensionId) return node;
		if (node.children) {
			const found = findNodeByDimensionId(node.children, dimensionId);
			if (found) return found;
		}
	}
	return null;
};

// 递归过滤自身及子节点
const filterSelfAndChildren = (nodes: AiProofreadingApi.DimensionNode[], excludeCode: string): AiProofreadingApi.DimensionNode[] => {
	return nodes
		.filter((node) => node.code !== excludeCode)
		.map((node) => ({
			...node,
			children: node.children ? filterSelfAndChildren(node.children, excludeCode) : undefined,
		}));
};

// 维度编码去重校验
const validateCode = (rule: any, value: any, callback: any) => {
	if (!value) {
		return callback();
	}

	// 如果是编辑状态且编码未改变，跳过校验
	if (form.dimensionId && originalCode.value && value === originalCode.value) {
		return callback();
	}

	// 调用后端接口检查编码是否已存在
	getDimensionDetails({ code: value })
		.then((response) => {
			const result = response.data;
			if (result && result.length > 0) {
				callback(new Error(t('aiProofreading.theDimensionCodeAlreadyExists')));
			} else {
				callback();
			}
		})
		.catch(() => {
			callback(new Error(t('aiProofreading.validationFailedTryAgain')));
		});
};

// 表单校验规则
const dataRules = ref({
	name: [
		{
			required: true,
			get message() {
				return t('aiProofreading.enterADimensionName');
			},
			trigger: 'blur',
		},
	],
	code: [
		{
			required: true,
			get message() {
				return t('aiProofreading.enterADimensionCode');
			},
			trigger: 'blur',
		},
		{ validator: validateCode, trigger: 'blur' },
	],
	defaultEnabled: [
		{
			required: true,
			get message() {
				return t('aiProofreading.selectWhetherToEnableByDefault');
			},
			trigger: 'change',
		},
	],
});

// 获取详情数据
const getDimensionData = async (dimensionId: string) => {
	try {
		loading.value = true;
		const { data } = await getDimensionDetails({ id: dimensionId });
		if (data && data.length > 0) {
			const detail = data[0];
			// 验证数据完整性
			if (!detail.code || !detail.name) {
				useMessage().error(t('aiProofreading.invalidDataFormat'));
				return;
			}

			// 保存原始编码，用于去重校验
			originalCode.value = detail.code || '';

			Object.assign(form, {
				dimensionId: detail.id,
				parentCode: detail.parentCode || null,
				name: detail.name || '',
				code: detail.code || '',
				description: detail.description || '',
				category: detail.category || '',
				sortOrder: detail.sortOrder || 0,
				defaultEnabled: Number(detail.defaultEnabled) || 0,
			});
		}
	} catch (error: any) {
		useMessage().error(error?.msg || t('aiProofreading.failedToLoadData'));
	} finally {
		loading.value = false;
	}
};

// 打开弹窗
const openDialog = async (dimensionId?: string, parentCode?: string) => {
	visible.value = true;

	// 先重置表单验证状态
	nextTick(() => {
		dataFormRef.value?.clearValidate();
	});

	if (dimensionId) {
		// 编辑模式：设置 dimensionId 并加载数据
		form.dimensionId = dimensionId;
		form.parentCode = null;
		form.name = '';
		form.code = '';
		form.description = '';
		form.category = '';
		form.sortOrder = 0;
		form.defaultEnabled = 1;
		await getDimensionData(dimensionId);
	} else {
		// 新增模式：重置所有字段
		originalCode.value = ''; // 新增模式清空原始编码
		form.dimensionId = null;
		form.parentCode = parentCode || null;
		form.name = '';
		form.code = '';
		form.description = '';
		form.category = '';
		form.sortOrder = 0;
		form.defaultEnabled = 1;
	}
};

// 提交表单
const onSubmit = async () => {
	loading.value = true;

	const valid = await dataFormRef.value.validate().catch(() => false);
	if (!valid) {
		loading.value = false;
		return false;
	}

	try {
		if (form.dimensionId) {
			// 修改模式 - 发送 Snowflake ID (string) 和 parentCode
			await updateDimension({
				id: form.dimensionId,
				parentCode: form.parentCode,
				name: form.name,
				code: form.code,
				description: form.description,
				category: form.category,
				sortOrder: form.sortOrder,
				defaultEnabled: form.defaultEnabled,
			});
			useMessage().success(t('aiProofreading.changesSaved'));
		} else {
			// 新增模式 - 不发送 id
			await addDimension({
				parentCode: form.parentCode,
				name: form.name,
				code: form.code,
				description: form.description,
				category: form.category,
				sortOrder: form.sortOrder,
				defaultEnabled: form.defaultEnabled,
			});
			useMessage().success(t('aiProofreading.added2'));
		}

		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err?.msg || t('aiProofreading.operationFailed'));
	} finally {
		loading.value = false;
	}
};

// 暴露方法给父组件
defineExpose({
	openDialog,
});
</script>
