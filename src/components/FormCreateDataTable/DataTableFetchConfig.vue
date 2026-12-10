<script setup lang="ts">
import { computed, inject, reactive, shallowRef, useTemplateRef, watch } from 'vue';
import FcDesigner from '@form-create/designer';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import DataTableRequestOptions from './DataTableRequestOptions.vue';
import type { DataTableRequestConfig } from './types';
import { resolveFormFieldTemplates } from './utils';

interface FormDescription {
	field?: string;
	title?: unknown;
	children?: FormDescription[];
}

interface FormFieldOption {
	field: string;
	label: string;
	template: string;
}

interface DesignerSetupState {
	activeRule?: { field?: string; props?: Record<string, any> };
	dragForm?: {
		api?: {
			fetch?: (config: DataTableRequestConfig) => Promise<any>;
			getValue?: (field: string) => any;
		};
	};
	getFormDescription?: () => FormDescription[];
}

interface DesignerInstance {
	setupState?: DesignerSetupState;
}

interface PreviewResult {
	success: boolean;
	time: number;
	data: string;
}

const props = defineProps<{
	modelValue?: DataTableRequestConfig | string;
	to?: string;
}>();
const emit = defineEmits<{
	'update:modelValue': [value: DataTableRequestConfig];
}>();

const designer = inject<DesignerInstance>('designer');
const visible = shallowRef(false);
const activeTab = shallowRef('request');
const previewLoading = shallowRef(false);
const previewResult = shallowRef<PreviewResult | null>(null);
const requestFormRef = useTemplateRef<FormInstance>('requestForm');
const draft = reactive<DataTableRequestConfig>({});

const formRules: FormRules<DataTableRequestConfig> = {
	action: [{ required: true, message: '请输入请求链接', trigger: 'blur' }],
	method: [{ required: true, message: '请选择请求方式', trigger: 'change' }],
	dataType: [{ required: true, message: '请选择数据类型', trigger: 'change' }],
};

const sourceRequest = computed<DataTableRequestConfig>(() => (typeof props.modelValue === 'object' && props.modelValue ? props.modelValue : {}));
const configured = computed(() => Boolean(sourceRequest.value.action));

const flattenFields = (rules: FormDescription[], activeField?: string): FormFieldOption[] => {
	const options: FormFieldOption[] = [];
	const fields = new Set<string>();
	const visit = (items: FormDescription[]) => {
		items.forEach((item) => {
			if (item.field && item.field !== activeField && !fields.has(item.field)) {
				fields.add(item.field);
				options.push({
					field: item.field,
					label: typeof item.title === 'string' && item.title ? `${item.title}（${item.field}）` : item.field,
					template: `{{ ${item.field} }}`,
				});
			}
			if (item.children?.length) visit(item.children);
		});
	};
	visit(rules || []);
	return options;
};

const fieldOptions = computed(() => {
	const setupState = designer?.setupState;
	return flattenFields(setupState?.getFormDescription?.() || [], setupState?.activeRule?.field);
});

const cloneRequest = (value: DataTableRequestConfig): DataTableRequestConfig => ({
	...value,
	method: value.method || 'GET',
	dataType: value.dataType || 'json',
	headers: { ...(value.headers || {}) },
	query: { ...(value.query || {}) },
	data: { ...(value.data || {}) },
});

const resetDraft = () => {
	Object.keys(draft).forEach((key) => delete draft[key]);
	Object.assign(draft, cloneRequest(sourceRequest.value));
	activeTab.value = 'request';
	previewResult.value = null;
};

const open = () => {
	resetDraft();
	visible.value = true;
};

const parseFunction = (value: string | Function | undefined) => {
	if (!value) return undefined;
	return typeof value === 'function' ? value : FcDesigner.designerForm.parseFn(value);
};

const normalizeDraft = (): DataTableRequestConfig => {
	const value = cloneRequest(draft);
	value.action = value.action?.trim();
	value.beforeFetch = parseFunction(value.beforeFetch);
	value.parse = parseFunction(value.parse);
	value.onError = parseFunction(value.onError);
	value.to = props.to || 'request';
	return value;
};

const validateRequest = async (): Promise<boolean> => {
	if (!requestFormRef.value) return false;
	try {
		await requestFormRef.value.validate();
		return true;
	} catch {
		activeTab.value = 'request';
		return false;
	}
};

const save = async () => {
	if (!(await validateRequest())) return;
	emit('update:modelValue', normalizeDraft());
	visible.value = false;
};

const buildPreviewRequest = (): DataTableRequestConfig => {
	const value = normalizeDraft();
	const setupState = designer?.setupState;
	const api = setupState?.dragForm?.api;
	const getValue = api?.getValue ? (field: string) => api.getValue?.(field) : undefined;
	value.headers = resolveFormFieldTemplates(value.headers || {}, getValue);
	value.query = resolveFormFieldTemplates(value.query || {}, getValue);
	value.data = resolveFormFieldTemplates(value.data || {}, getValue);

	const tableProps = setupState?.activeRule?.props || {};
	if (tableProps.paginationEnabled !== false) {
		value.query[tableProps.currentParam || 'current'] = 1;
		value.query[tableProps.sizeParam || 'size'] = Number(tableProps.pageSize) || 10;
	}
	return value;
};

const stringifyPreview = (value: unknown): string => {
	try {
		return JSON.stringify(value, null, 2);
	} catch {
		return String(value);
	}
};

const previewData = async () => {
	if (!(await validateRequest())) return;
	const fetch = designer?.setupState?.dragForm?.api?.fetch;
	if (!fetch) {
		ElMessage.error('当前设计器未提供请求能力');
		return;
	}

	previewLoading.value = true;
	previewResult.value = null;
	const startTime = Date.now();
	try {
		const response = await fetch(buildPreviewRequest());
		previewResult.value = { success: true, time: Date.now() - startTime, data: stringifyPreview(response) };
	} catch (error) {
		previewResult.value = {
			success: false,
			time: Date.now() - startTime,
			data: error instanceof Error ? error.message : '请求失败',
		};
	} finally {
		previewLoading.value = false;
	}
};

watch(
	() => props.modelValue,
	() => {
		if (!visible.value) resetDraft();
	},
	{ deep: true, immediate: true }
);
</script>

<template>
	<div class="w-full">
		<el-badge class="w-full" type="warning" is-dot :hidden="!configured">
			<el-button class="w-full !border-primary !text-primary" size="small" @click="open">编辑数据</el-button>
		</el-badge>

		<el-dialog v-model="visible" title="远程数据" width="1080px" append-to-body destroy-on-close :close-on-click-modal="false">
			<el-tabs v-model="activeTab" class="w-full">
				<el-tab-pane label="请求配置" name="request">
					<el-scrollbar height="520px">
						<el-form ref="requestForm" :model="draft" :rules="formRules" label-width="90px" class="pr-4 pt-3.5">
							<el-form-item label="请求链接" prop="action">
								<el-input v-model="draft.action" placeholder="例如：/api/admin/user/page" />
							</el-form-item>
							<el-form-item label="请求方式" prop="method">
								<el-radio-group v-model="draft.method">
									<el-radio value="GET">GET</el-radio>
									<el-radio value="POST">POST</el-radio>
								</el-radio-group>
							</el-form-item>
							<el-form-item label="数据类型" prop="dataType">
								<el-radio-group v-model="draft.dataType">
									<el-radio value="json">JSON</el-radio>
									<el-radio value="formData">FormData</el-radio>
								</el-radio-group>
							</el-form-item>
							<el-alert
								class="mb-3.5 ml-[90px] w-[calc(100%_-_90px)]"
								type="info"
								show-icon
								:closable="false"
								title="值支持直接输入静态内容，也可以选择当前表单字段；字段值以 {{ 字段ID }} 保存，并在请求时动态读取。"
							/>
							<el-form-item label="请求头部">
								<DataTableRequestOptions v-model="draft.headers" :field-options="fieldOptions" />
							</el-form-item>
							<el-form-item label="请求参数">
								<DataTableRequestOptions v-model="draft.query" :field-options="fieldOptions" />
							</el-form-item>
							<el-form-item label="附带数据">
								<DataTableRequestOptions v-model="draft.data" :field-options="fieldOptions" />
							</el-form-item>
						</el-form>
					</el-scrollbar>
				</el-tab-pane>
				<el-tab-pane label="前置处理" name="beforeFetch">
					<div class="p-6">
						<component :is="'FnInput'" v-model="draft.beforeFetch" name="beforeFetch" title="前置处理" :args="['config', 'data']">
							编辑前置处理函数
						</component>
					</div>
				</el-tab-pane>
				<el-tab-pane label="数据处理" name="parse">
					<div class="p-6">
						<component :is="'FnInput'" v-model="draft.parse" name="parse" title="数据处理" :args="[{ name: 'res', info: '接口响应' }, 'rule', 'api']">
							编辑数据处理函数
						</component>
					</div>
				</el-tab-pane>
				<el-tab-pane label="错误处理" name="onError">
					<div class="p-6">
						<component :is="'FnInput'" v-model="draft.onError" name="onError" title="错误处理" :args="['e']"> 编辑错误处理函数 </component>
					</div>
				</el-tab-pane>
			</el-tabs>

			<div class="mt-3.5 rounded-[6px] border border-br-extra-light">
				<div class="flex items-center justify-between bg-fill-light px-3.5 py-2.5">
					<span>预览响应数据</span>
					<el-button size="small" type="primary" :loading="previewLoading" @click="previewData">测试请求</el-button>
				</div>
				<div class="max-h-[180px] overflow-auto px-3.5 py-3">
					<div v-if="!previewResult" class="p-[22px] text-center text-[var(--el-text-color-secondary)]">点击“测试请求”预览响应数据</div>
					<template v-else>
						<div class="mb-2 flex items-center justify-start gap-2.5 text-[var(--el-text-color-secondary)]">
							<el-tag :type="previewResult.success ? 'success' : 'danger'">
								{{ previewResult.success ? '成功' : '失败' }}
							</el-tag>
							<span>{{ previewResult.time }}ms</span>
						</div>
						<pre class="m-0 whitespace-pre-wrap [word-break:break-word]">{{ previewResult.data }}</pre>
					</template>
				</div>
			</div>

			<template #footer>
				<el-button @click="visible = false">取消</el-button>
				<el-button type="primary" @click="save">确定</el-button>
			</template>
		</el-dialog>
	</div>
</template>
