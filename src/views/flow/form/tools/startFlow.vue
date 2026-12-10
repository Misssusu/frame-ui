<template>
	<div>
		<el-drawer v-model="drawerVisible" :size="isFullscreen ? '100%' : '70%'" direction="rtl" destroy-on-close @closed="handleDrawerClosed">
			<template #header>
				<div class="flex items-center justify-between w-full">
					<span>发起流程</span>
					<el-button :icon="isFullscreen ? 'ScaleToOriginal' : 'FullScreen'" text @click="isFullscreen = !isFullscreen" />
				</div>
			</template>
			<template #default>
				<el-row>
					<el-col :span="16">
						<el-form label-position="top">
							<!-- 情况一：动态表单 -->
							<div v-if="!dynamicFormComponent">
								<FormCreate :rule="rule" v-model="formData" v-model:api="fApi" :option="option" />
							</div>
							<!-- 情况二：自定义业务表单 -->
							<div v-else>
								<el-alert title="自定义业务表单由业务页面保存草稿。" type="info" :closable="false" />
								<component :is="dynamicFormComponent.component" v-bind="dynamicFormComponent.props" @update:modelValue="handleBusinessFormChange" />
							</div>
						</el-form>
					</el-col>
					<el-col :span="8">
						<flow-node-format :selectUserNodeId="selectUserNodeId" :flow-id="currentOpenFlow?.flowId" ref="flowNodeFormatRef"></flow-node-format>
					</el-col>
				</el-row>
			</template>
			<template #footer v-if="!dynamicFormComponent">
				<div class="flex justify-center">
					<el-button @click="drawerVisible = false">取消</el-button>
					<el-button :loading="savingDraft" :disabled="submitLoading" @click="saveApplicationDraft">保存申请草稿</el-button>
					<el-button type="primary" :loading="submitLoading" :disabled="savingDraft" @click="submitProcess">提交</el-button>
				</div>
			</template>
		</el-drawer>
	</div>
</template>
<script setup lang="ts">
import { saveDraft, deleteDraft, type FlowDraft } from '/@/api/flow/workspace';
import FlowNodeFormat from '/@/views/flow/form/tools/FlowNodeFormatData.vue';
import { openFlowForm, startFlow } from '/@/api/flow/flow';
import { ElMessage } from 'element-plus';
import FcDesigner from '@form-create/designer';
import { Api } from '@form-create/element-ui';
import FormCreate from '/@/components/FormCreate/index.vue';
import { processFormItemsWithPerms } from '/@/views/flow/workflow/utils/formPermissions';
import { createDynamicFormComponent, type DynamicFormComponent } from '/@/views/flow/workflow/utils/dynamicComponent';
import { initFormCreateFetch } from '/@/views/flow/workflow/utils/formCreateFetch';

// 初始化 form-create fetch 拦截器
initFormCreateFetch();

// 定义接口
interface FlowData {
	flowId: string;
	[key: string]: any;
}

interface FormDataType {
	[key: string]: any;
}

// Api 类型
const fApi = ref<Api>();
const formData = ref<FormDataType>({});
// form-create 可能只回传已注册字段，保留入口业务参数和已有隐藏字段值。
const initialFormData = ref<Record<string, unknown>>({});
const option = ref<any>({});

// 类型是 Rule Array
const rule = ref<any>([]);
const dynamicFormComponent = shallowRef<DynamicFormComponent | null>(null); // 动态表单组件
const businessFormData = ref<Record<string, any>>({}); // 业务表单数据

const drawerVisible = ref<Boolean>(false);
const submitLoading = ref(false);
const savingDraft = ref(false);
const currentDraft = ref<FlowDraft>();
const definitionVersion = ref('');
// 每次打开或关闭均失效旧请求，包括重复打开同一流程。
let applicationSession = 0;
let closingSession = 0;
watch(
	drawerVisible,
	(visible) => {
		if (!visible) closingSession = ++applicationSession;
	},
	{ flush: 'sync' }
);
const saveApplicationDraft = async () => {
	if (!currentOpenFlow.value || savingDraft.value || submitLoading.value) return;
	const session = applicationSession;
	savingDraft.value = true;
	try {
		const { data } = await saveDraft({
			id: currentDraft.value?.id,
			revision: currentDraft.value?.revision || 0,
			kind: 'APPLICATION',
			flowId: currentOpenFlow.value.flowId,
			title: currentOpenFlow.value.name || '流程申请',
			payload: JSON.stringify({
				version: definitionVersion.value,
				formData: { ...initialFormData.value, ...formData.value },
				nodeUser: flowNodeFormatRef.value?.nodeUser || {},
			}),
		});
		if (session !== applicationSession) return;
		currentDraft.value = data;
		ElMessage.success('草稿已保存，下次点击此流程的“立即发起”可继续填写');
	} catch (error) {
		if (session !== applicationSession) return;
		ElMessage.error((error as { msg?: string } | null)?.msg || '申请草稿保存失败，请稍后重试');
	} finally {
		if (session === applicationSession) savingDraft.value = false;
	}
};
const restoreDraft = async (draft: FlowDraft, initialData: Record<string, unknown> = {}) => {
	if (submitLoading.value) return;
	let session = applicationSession;
	try {
		const payload = JSON.parse(draft.payload);
		drawerVisible.value = false;
		session = ++applicationSession;
		savingDraft.value = false;
		currentDraft.value = undefined;
		formData.value = {};
		initialFormData.value = {};
		currentOpenFlow.value = { flowId: draft.flowId, name: draft.title };
		await startProcess(currentOpenFlow.value, { ...payload.formData, ...initialData }, payload.version);
		await nextTick();
		if (session !== applicationSession) return;
		if (flowNodeFormatRef.value) flowNodeFormatRef.value.nodeUser = payload.nodeUser || {};
		currentDraft.value = draft;
	} catch (error) {
		if (session === applicationSession) {
			ElMessage.error(
				(error as { msg?: string } | null)?.msg ||
					(error instanceof Error && !(error instanceof SyntaxError) ? error.message : '申请草稿恢复失败，请稍后重试')
			);
		}
	}
};
const isFullscreen = ref(false);
const currentOpenFlow = ref<FlowData | undefined>();

// 处理业务表单数据变化
const handleBusinessFormChange = (data: any) => {
	businessFormData.value = data;
};

// 校验审批人选择完整性
const validateFlowNode = () => {
	if (flowNodeFormatRef.value) {
		flowNodeValidateResult.value = flowNodeFormatRef.value.validate();
		return flowNodeValidateResult.value;
	}
	return false;
};

// 审批人工具方法（提供给子组件使用）
// 使用 markRaw 避免 Vue 进行响应式追踪
const flowHelper = markRaw({
	// 校验审批人
	validate: () => {
		if (!flowNodeFormatRef.value) return true; // 没有审批人组件时直接通过
		const isValid = flowNodeFormatRef.value.validate();
		if (!isValid) {
			ElMessage.warning('请选好各审批环节的处理人');
		}
		return isValid;
	},

	// 获取流程数据（包含审批人信息，包装在 flowParamMap 中）
	getFlowData: () => {
		if (!flowNodeFormatRef.value) return {};
		const approverData = flowNodeFormatRef.value.formatSelectNodeUser();
		return {
			flowParamMap: { ...approverData },
		};
	},

	// 获取审批人原始数据
	getRawApproverData: () => {
		if (!flowNodeFormatRef.value) return {};
		return flowNodeFormatRef.value.formatSelectNodeUser();
	},
});

const submitProcess = async () => {
	if (savingDraft.value || submitLoading.value) return;
	const session = applicationSession;
	const draft = currentDraft.value;
	let validate = flowNodeFormatRef.value.validate();
	if (!validate) {
		ElMessage.warning('请选好各审批环节的处理人');
		return;
	}

	let param: Record<string, any> = flowNodeFormatRef.value.formatSelectNodeUser();

	// 根据表单类型处理数据
	if (dynamicFormComponent.value) {
		// 使用业务表单数据
		Object.assign(param, businessFormData.value);
	} else {
		// 将动态表单数据 push 到 param 里面
		Object.assign(param, initialFormData.value, formData.value);
	}

	const data = {
		flowId: currentOpenFlow.value?.flowId || '',
		paramMap: param,
	};

	// 验证开始即锁定提交，草稿保存不能与提交清理并发。
	if (!fApi.value) return;
	submitLoading.value = true;
	let formValidated = false;
	try {
		await fApi.value.submit();
		formValidated = true;
		if (session !== applicationSession) return;
		await startFlow(data);
		if (draft) {
			try {
				const { data: deleted } = await deleteDraft(draft.id, draft.revision);
				if (!deleted) throw new Error('草稿版本已变化');
			} catch {
				if (session === applicationSession) ElMessage.warning('申请已提交，但草稿未能删除，可稍后点击此流程的“立即发起”手动删除');
			}
		}
		if (session !== applicationSession) return;
		currentDraft.value = undefined;
		ElMessage.success('提交成功');
		submitLoading.value = false;
		drawerVisible.value = false;
	} catch (error) {
		// 校验失败由表单标注；普通接口错误需要在当前申请中提示。
		if (formValidated && session === applicationSession) {
			ElMessage.error((error as { msg?: string } | null)?.msg || '申请提交失败，请稍后重试');
		}
	} finally {
		if (session === applicationSession) submitLoading.value = false;
	}
};

const handle = (row: FlowData, initialData: Record<string, unknown> = {}) => {
	if (submitLoading.value) return;
	drawerVisible.value = false;
	applicationSession++;
	const session = applicationSession;
	savingDraft.value = false;
	currentDraft.value = undefined;
	formData.value = {};
	initialFormData.value = {};
	currentOpenFlow.value = row;
	void startProcess(row, initialData).catch((error) => {
		if (session !== applicationSession) return;
		ElMessage.error(error?.msg || error?.message || '表单加载失败，无法填写');
	});
};

defineExpose({ handle, restoreDraft });

const selectUserNodeId = ref<String[]>([]);

const startProcess = (f: FlowData, initialData: Record<string, unknown> = {}, draftVersion?: string) => {
	const session = applicationSession;
	return openFlowForm(f.flowId, initialData, draftVersion).then((res) => {
		if (session !== applicationSession) return;
		const { data } = res;
		if (draftVersion !== undefined && String(data.uniqueId || '') !== draftVersion) {
			throw new Error('流程已发布新版本，该草稿暂不能恢复。请保留草稿并重新填写新申请。');
		}
		definitionVersion.value = String(data.uniqueId || '');
		if (currentOpenFlow.value) currentOpenFlow.value.name = data.name;
		const { formItems, formPerms = {}, formConfig } = data;
		initialFormData.value = data.formData || {};
		formData.value = { ...initialFormData.value };

		// 重置动态表单组件
		dynamicFormComponent.value = null;
		businessFormData.value = {};

		// 检查是否有formConfig，判断表单类型
		if (formConfig) {
			option.value = JSON.parse(formConfig).formOption || {};
			const dynamicComponent = createDynamicFormComponent(formConfig);
			if (dynamicComponent) {
				if (draftVersion !== undefined) throw new Error('请到对应业务页面保存或打开这份表单的草稿');
				// 使用自定义业务表单
				// 修改props，去掉readonly属性（发起流程时是可编辑的）
				dynamicComponent.props = {
					...dynamicComponent.props,
					readonly: false,
					flowHelper: flowHelper,
				};
				dynamicFormComponent.value = dynamicComponent;
			} else {
				// 使用动态表单
				setupDynamicFormForStart(formItems, formPerms);
			}
		} else {
			// 兼容旧版本，使用动态表单
			setupDynamicFormForStart(formItems, formPerms);
		}

		selectUserNodeId.value = data.selectUserNodeId;
		drawerVisible.value = true;
	});
};

// 设置动态表单的辅助函数（用于发起流程）
const setupDynamicFormForStart = (formItems: any, formPerms: any) => {
	// 解析表单项
	const parsedFormItems = FcDesigner.formCreate.parseJson(formItems);
	// 处理表单权限
	const itemsWithPerms = processFormItemsWithPerms(parsedFormItems, formPerms);

	rule.value = itemsWithPerms;
};

const flowNodeFormatRef = ref();
const flowNodeValidateResult = ref(false); // 审批人校验结果

// 监听审批人选择变化，实时更新校验结果
watch(
	() => flowNodeFormatRef.value?.nodeUser,
	() => {
		validateFlowNode();
	},
	{ deep: true }
);

const handleDrawerClosed = () => {
	if (drawerVisible.value || closingSession !== applicationSession) return;
	submitLoading.value = false;
	savingDraft.value = false;
	currentDraft.value = undefined;
	formData.value = {};
	initialFormData.value = {};
	businessFormData.value = {};
	dynamicFormComponent.value = null;
	if (fApi.value) {
		fApi.value.resetFields();
	}
	// Reset other related data
	currentOpenFlow.value = undefined;
};
</script>
