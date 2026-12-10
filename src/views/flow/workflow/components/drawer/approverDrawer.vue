<template>
	<el-drawer
		v-model="visible"
		:append-to-body="true"
		title="审批人设置"
		:show-close="true"
		size="min(440px, 92vw)"
		:before-close="saveApprover"
		@open="openEvent"
	>
		<el-tabs type="border-card">
			<el-tab-pane label="设置审批人">
				<el-radio-group v-model="approverConfig.assignedType" class="ml-4" @change="assignedTypeChangeEvent">
					<el-row>
						<el-col v-for="{ value, label } in setTypes" :key="value" :span="8">
							<el-radio :value="value" :disabled="value === 8 && !isDynamicForm">{{ label }} </el-radio>
						</el-col>
					</el-row>
				</el-radio-group>

				<el-divider />
				<template v-if="approverConfig.assignedType === 2">
					<h4>选择部门</h4>
					<select-show class="mt-4 ml-2" v-model:orgList="approverConfig.nodeUserList" type="dept"></select-show>
				</template>
				<template v-if="approverConfig.assignedType === 3">
					<h4>选择角色</h4>

					<select-show class="mt-4 ml-2" v-model:orgList="approverConfig.nodeUserList" type="role" :multiple="true"></select-show>
				</template>
				<template v-if="approverConfig.assignedType === 1">
					<h4>选择成员</h4>

					<select-show class="mt-4 ml-2" v-model:orgList="approverConfig.nodeUserList" type="user" :multiple="true"></select-show>
				</template>
				<template v-if="approverConfig.assignedType === 8">
					<h4>人员控件</h4>
					<el-select v-model="approverConfig.formUserId" clearable class="m-2" placeholder="请选择审批表单" size="large">
						<el-option v-for="item in step2FormUserList" :key="item.field" :label="item.title" :value="item.field" />
					</el-select>
				</template>
				<template v-if="approverConfig.assignedType === 10">
					<h4>
						流程表达式 <Tip content="通过Spring Bean动态获取审批人，支持传递execution执行上下文对象。语法：${beanName.methodName(execution)}" />
					</h4>
					<el-input v-model="approverConfig.assignExpressName" placeholder="请输入规则名称（方便节点回显）..." class="m-2 mb-3" clearable />
					<el-input v-model="approverConfig.assignExpress" type="textarea" :rows="4" placeholder="请输入流程表达式..." class="m-2" clearable />
				</template>
				<template v-if="approverConfig.assignedType === 7">
					<h4>审批终点</h4>
					<span style="margin-right: 5px; font-size: 14px">到第</span>
					<el-input-number v-model="approverConfig.deptLeaderLevel" :step="1" :min="1" :max="20" step-strictly size="small" />
					<span style="margin-left: 5px; font-size: 14px">级部门主管终止</span>
				</template>
				<template v-if="approverConfig.assignedType === 4">
					<h4>选择方式</h4>
					<el-radio-group v-model="approverConfig.multiple" class="ml-4">
						<el-radio :value="false" size="large">单选</el-radio>
						<el-radio :value="true" size="large">多选</el-radio>
					</el-radio-group>
				</template>
				<template v-if="isMultipleApproval">
					<h4>多人审批时采用的审批方式</h4>
					<el-radio-group v-model="approverConfig.multipleMode" class="ml-4">
						<p style="display: block; width: 100%">
							<el-radio :value="1" size="large">会签(需要所有审批人同意)</el-radio>
						</p>
						<p style="display: block; width: 100%">
							<el-radio :value="2" size="large">或签(一名审批人同意即可)</el-radio>
						</p>
						<p style="display: block; width: 100%">
							<el-radio :value="3" size="large">依次审批(按顺序依次审批)</el-radio>
						</p>
					</el-radio-group>
					<div
						v-if="approverConfig.multipleMode === 1"
						class="mt-3 flex items-center justify-between rounded-lg bg-slate-50 px-4 py-3 dark:bg-slate-800"
					>
						<div>
							<div class="font-medium text-slate-800 dark:text-slate-100">允许审批人加签</div>
							<div class="mt-1 text-sm text-slate-600 dark:text-slate-300">原始审批人可在处理前动态追加会签人</div>
						</div>
						<el-switch v-model="approverConfig.allowAddSign" />
					</div>
				</template>
				<el-divider />

				<h4>审批人为空时</h4>
				<el-radio-group v-model="approverConfig.nobody.handler" class="ml-4">
					<el-radio value="TO_PASS" size="large">自动通过</el-radio>
					<el-radio value="TO_REFUSE" size="large">自动拒绝</el-radio>
					<el-radio value="TO_END" size="large">自动结束</el-radio>
					<el-radio value="TO_ADMIN" size="large">转交给管理员</el-radio>
					<el-radio value="TO_USER" size="large">指定人员</el-radio>
				</el-radio-group>
				<select-show
					class="mt-4 ml-2"
					v-if="approverConfig?.nobody.handler === 'TO_USER'"
					v-model:orgList="approverConfig.nobody.assignedUser"
					type="user"
					:multiple="false"
				></select-show>

				<el-divider />

				<template v-if="approverConfig.refuse?.handler">
					<h4 class="mb-3">审批被拒绝</h4>
					<div class="space-y-3">
						<div class="flex items-center">
							<el-radio v-model="approverConfig.refuse.handler" value="TO_END" size="large" class="!mr-6"> 直接结束流程 </el-radio>
						</div>
						<div class="flex items-center gap-3" v-if="rejectNodeList.length > 0">
							<el-radio v-model="approverConfig.refuse.handler" value="TO_NODE" size="large" class="!mr-0 whitespace-nowrap">
								驳回到指定节点
							</el-radio>
							<el-select
								v-if="approverConfig.refuse.handler === 'TO_NODE'"
								v-model="approverConfig.refuse.nodeId"
								placeholder="请选择驳回节点"
								class="flex-1"
							>
								<el-option v-for="item in rejectNodeList" :key="item.id" :label="item.name" :value="item.id" />
							</el-select>
						</div>
						<div class="flex items-center">
							<el-radio v-model="approverConfig.refuse.handler" value="TO_START" size="large" class="!mr-6"> 驳回到发起人 </el-radio>
						</div>
					</div>
				</template>
			</el-tab-pane>
			<el-tab-pane label="表单权限" v-if="isDynamicForm">
				<RestFormPermission v-model="approverConfig.formPermissionConfig" />
				<form-perm :form-perm="approverConfig.formPerms"></form-perm>
			</el-tab-pane>
			<el-tab-pane label="事件通知">
				<div class="flex flex-col gap-6 px-0.5 pb-1 pt-1.5">
					<event-config v-model="approverConfig.eventConfig" />
					<section class="border-t border-solid border-[var(--el-border-color-lighter)] pt-[22px]" aria-labelledby="approval-reminder-label">
						<label
							id="approval-reminder-label"
							for="approval-reminder-minutes"
							class="block text-sm font-semibold leading-[22px] text-[var(--el-text-color-primary)]"
							>超时提醒</label
						>
						<p id="approval-reminder-help" class="mb-3.5 mt-1.5 text-xs leading-5 text-[var(--el-text-color-secondary)]">
							任务超过设定时长未处理时，提醒当前审批人一次。
						</p>
						<div class="flex items-center gap-2.5">
							<el-input-number
								id="approval-reminder-minutes"
								class="!w-[180px] max-w-[calc(100%-40px)]"
								v-model="approverConfig.reminderMinutes"
								:min="0"
								:max="525600"
								:precision="0"
								controls-position="right"
								aria-describedby="approval-reminder-help approval-reminder-hint"
							/>
							<span class="text-[13px] text-[var(--el-text-color-regular)]">分钟</span>
						</div>
						<p id="approval-reminder-hint" class="mb-0 mt-2.5 text-xs leading-5 text-[var(--el-text-color-secondary)]">
							设为 0 关闭提醒。时长从任务创建起计算，包含非工作时间。
						</p>
					</section>
				</div>
			</el-tab-pane>
		</el-tabs>
	</el-drawer>
</template>
<script setup lang="ts">
import { setTypes } from '../../utils';
import { useStore } from '../../stores/index';
import { useFlowStore } from '../../stores/flow';
import FormPerm from './components/formPerm.vue';
import RestFormPermission from './components/RestFormPermission.vue';
import EventConfig from './components/eventConfig.vue';
import selectShow from '/@/components/OrgSelector/index.vue';
import { validateNull } from '/@/utils/validate';
import other from '/@/utils/other';
import { flattenFormItems } from '../../utils';
import { BpmModelFormType } from '/@/views/flow/form/const/constants';

let flowStore = useFlowStore();

// 驳回节点列表
const rejectNodeList = computed(() => {
	let values = [];
	const excType = [1];
	const arr = {};
	const obj = {};

	produceSerialNodeList(undefined, flowStore.step3, arr, obj, true);

	const k = arr[approverConfig.value.id];

	if (k == undefined) {
		return [];
	}

	for (const item of k) {
		const type = obj[item].type;
		if (excType.indexOf(type) > -1 && obj[item].id != approverConfig.value.id) {
			values.push({ id: obj[item].id, name: obj[item].nodeName });
		}
	}
	return values;
});

function produceSerialNodeList(parentId, process, nodeArr, nodeObj, noBranch) {
	if (validateNull(process?.id)) {
		return;
	}
	const nodeId = process.id;
	nodeObj[nodeId] = process;

	if (validateNull(parentId)) {
		const arr = [];
		arr.push(nodeId);
		nodeArr[nodeId] = arr;
	} else {
		const p = nodeArr[parentId];
		let parentType = nodeObj[parentId].type;

		if ((parentType == 5 || parentType == 8) && !noBranch) {
			nodeArr[nodeId] = [];
		} else {
			const arr1 = other.deepClone(p);
			arr1.push(nodeId);
			nodeArr[nodeId] = arr1;
		}
	}

	const type = process.type;
	const children = process.childNode;

	if (type === 5 || type === 8 || type === 4) {
		const branchs = process.conditionNodes;
		for (const item of branchs) {
			produceSerialNodeList(nodeId, item, nodeArr, nodeObj, false);
		}

		if (!validateNull(children?.id)) {
			produceSerialNodeList(nodeId, children, nodeArr, nodeObj, true);
		}
	} else {
		if (!validateNull(children?.id)) {
			produceSerialNodeList(nodeId, children, nodeArr, nodeObj, true);
		}
	}
}

const step2FormList = computed(() => {
	const formRule = flowStore.step2.formRule || [];
	// 使用 flattenFormItems 处理嵌套的子表单数据
	return flattenFormItems(formRule);
});

// 判断是否是动态表单类型
const isDynamicForm = computed(() => {
	return flowStore.step2.formType === BpmModelFormType.NORMAL;
});

const step2FormUserList = computed(() => {
	// step2FormList 现在已经是扁平化处理后的数据，直接使用即可
	const flattenedList = step2FormList.value;
	return flattenedList.filter((res) => res.type === 'OrgSelector' && res.props?.type === 'user');
});

const openEvent = () => {
	// step2FormList 已经是扁平化处理后的数据
	let value = step2FormList.value;
	let formPerms = approverConfig.value.formPerms || {};

	// 初始化默认权限 - 现在处理的是扁平化后的表单项
	for (const item of value) {
		if (item.field && !formPerms[item.field]) {
			formPerms[item.field] = 'R';
		}
	}

	approverConfig.value.formPerms = formPerms;
};

let approverConfig = ref({
	assignedType: 1,
	nodeUserList: [],
	assignExpress: '',
	assignExpressName: '',
	formUserId: '',
	formUserName: '',
	deptLeaderLevel: 1,
	multiple: false,
	multipleMode: 1,
	allowAddSign: false,
	nobody: {
		handler: 'TO_PASS',
		assignedUser: [],
	},
	refuse: {
		handler: 'TO_END',
		nodeId: '',
	},
	formPerms: {},
	eventConfig: '',
	reminderMinutes: 0,
	error: false,
});

let store = useStore();
let { setApproverConfig, setApprover } = store;
let approverConfigData = computed(() => store.approverConfigData);
let approverDrawer = computed(() => store.approverDrawer);
let visible = computed({
	get() {
		return approverDrawer.value;
	},
	set() {
		closeDrawer();
	},
});
//用户表单是否是多选
const isMultiUserForm = (id) => {
	if (!id) {
		return false;
	}
	return step2FormUserList.value.find((res) => res.field === id)?.props.multiple;
};

interface AddSignApproverConfig {
	multiple?: boolean;
	assignedType?: number;
	nodeUserList?: unknown[];
	deptLeaderLevel?: number;
	formUserId?: string;
	multipleMode?: number;
	allowAddSign?: boolean;
}

const isMultipleApprovalConfig = (config: AddSignApproverConfig) =>
	(config.multiple === true && config.assignedType === 4) ||
	(config.assignedType === 1 && (config.nodeUserList?.length ?? 0) > 1) ||
	config.assignedType === 2 ||
	config.assignedType === 3 ||
	(config.assignedType === 7 && (config.deptLeaderLevel ?? 0) > 1) ||
	(config.assignedType === 8 && isMultiUserForm(config.formUserId));

const isMultipleApproval = computed(() => isMultipleApprovalConfig(approverConfig.value));

watch(approverConfigData, (val) => {
	const value = { allowAddSign: false, ...val.value };
	if (!isMultipleApprovalConfig(value) || value.multipleMode !== 1) value.allowAddSign = false;
	approverConfig.value = value;
});

watch(
	[isMultipleApproval, () => approverConfig.value.multipleMode],
	([multipleApproval, multipleMode]) => {
		if (!multipleApproval || multipleMode !== 1) approverConfig.value.allowAddSign = false;
	},
	{ immediate: true }
);
//监听用户选择表单值变化
watch(
	() => approverConfig.value.formUserId,
	(val) => {
		if (val) {
			approverConfig.value.formUserName =
				step2FormUserList.value.filter((res) => res.field === val)[0].title || step2FormUserList.value.filter((res) => res.field === val)[0].field;
			approverConfig.value.multiple = Boolean(isMultiUserForm(val));
		}
	}
);

//审批人类型变化
const assignedTypeChangeEvent = () => {
	approverConfig.value.nodeUserList = [];
	// 清理流程表达式
	if (approverConfig.value.assignedType !== 10) {
		approverConfig.value.assignExpress = '';
		approverConfig.value.assignExpressName = '';
	}
	// 清理其他相关字段
	if (approverConfig.value.assignedType !== 8) {
		approverConfig.value.formUserId = '';
		approverConfig.value.formUserName = '';
	}
	if (approverConfig.value.assignedType !== 7) {
		approverConfig.value.deptLeaderLevel = 1;
	}
};

const saveApprover = () => {
	approverConfig.value.eventConfig = approverConfig.value.eventConfig?.trim() || '';
	approverConfig.value.error = !checkApproval(approverConfig.value);
	setApproverConfig({
		value: approverConfig.value,
		flag: true,
		id: approverConfigData.value.id,
	});
	closeDrawer();
};
const closeDrawer = () => {
	setApprover(false);
};

const checkApproval = (nodeConfig) => {
	if (nodeConfig.assignedType == 1 || nodeConfig.assignedType == 3) {
		//指定成员
		if (nodeConfig.nodeUserList.length == 0) {
			return false;
		}
	} else if (nodeConfig.assignedType == 8 && nodeConfig.formUserId.length == 0) {
		//表单
		return false;
	} else if (nodeConfig.assignedType == 10) {
		//流程表达式
		if (!nodeConfig.assignExpress || nodeConfig.assignExpress.trim().length == 0) {
			return false;
		}
	}

	//审批人为空
	if (nodeConfig?.nobody?.handler === 'TO_USER' && nodeConfig.nobody.assignedUser.length === 0) {
		return false;
	}
	//操作权限
	let operList = nodeConfig.operList;
	let length = operList?.filter((res) => res.checked).length;
	if (length == 0) {
		return false;
	}

	return true;
};
</script>
<style scoped></style>
