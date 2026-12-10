<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDebounceFn } from '@vueuse/core';
import { computed, shallowRef, watch } from 'vue';
import { OfficeBuilding, Search } from '@element-plus/icons-vue';
import { deptTree, orgTree, orgTreeSearcheUser } from '/@/api/admin/dept';
import type { OrgItem } from '/@/components/OrgSelector/types';

type PickerMode = 'dept' | 'user';

interface OrgTreeData {
	titleDepartments?: OrgItem[];
	employees?: OrgItem[];
}

interface DepartmentTreeNode {
	id: OrgItem['id'];
	name: string;
	children?: DepartmentTreeNode[];
}

const props = withDefaults(defineProps<{ disabledUsernames?: string[] }>(), {
	disabledUsernames: () => [],
});
const selectedUsers = defineModel<OrgItem[]>({ default: () => [] });

const mode = shallowRef<PickerMode>('dept');
const keyword = shallowRef('');
const loading = shallowRef(false);
const currentDeptId = shallowRef<OrgItem['id']>(0);
const departmentTree = shallowRef<DepartmentTreeNode[]>([]);
const departmentPath = shallowRef<OrgItem[]>([]);
const users = shallowRef<OrgItem[]>([]);
const currentPage = shallowRef(1);
const pageSize = 8;

const normalizeDepartment = (item: OrgItem): OrgItem => ({
	...item,
	id: item.deptId ?? item.id,
	type: 'dept',
});

const normalizeUser = (item: OrgItem): OrgItem => ({
	...item,
	type: 'user',
});

const disabledUsernameSet = computed(() => new Set(props.disabledUsernames.map((username) => username.toLowerCase())));
const selectedIdSet = computed(() => new Set(selectedUsers.value.map((item) => String(item.id))));
const filterDepartmentTree = (nodes: DepartmentTreeNode[], value: string): DepartmentTreeNode[] =>
	nodes.reduce<DepartmentTreeNode[]>((result, node) => {
		const children = filterDepartmentTree(node.children ?? [], value);
		if (node.name.toLowerCase().includes(value) || children.length) result.push({ ...node, children });
		return result;
	}, []);
const visibleDepartmentTree = computed<DepartmentTreeNode[]>(() => {
	const value = keyword.value.trim().toLowerCase();
	const children = value ? filterDepartmentTree(departmentTree.value, value) : departmentTree.value;
	return [
		{
			id: 0,
			get name() {
				return t('aiGatewayUi.allDepartments');
			},
			children,
		},
	];
});
const pagedUsers = computed(() => {
	const start = (currentPage.value - 1) * pageSize;
	return users.value.slice(start, start + pageSize);
});
const selectablePageUsers = computed(() => pagedUsers.value.filter((item) => !isAlreadyOpen(item)));
const allPageSelected = computed(
	() => selectablePageUsers.value.length > 0 && selectablePageUsers.value.every((item) => selectedIdSet.value.has(String(item.id)))
);
const somePageSelected = computed(() => !allPageSelected.value && selectablePageUsers.value.some((item) => selectedIdSet.value.has(String(item.id))));
const currentDepartmentName = computed(() => departmentPath.value.map((item) => item.name).join(' / ') || t('aiGatewayUi.allDepartments'));

const isAlreadyOpen = (item: OrgItem) => disabledUsernameSet.value.has(item.name.toLowerCase());
const isSelected = (item: OrgItem) => selectedIdSet.value.has(String(item.id));
const userStatusText = (item: OrgItem) => (isAlreadyOpen(item) ? t('aiGatewayUi.enabled') : t('aiGatewayUi.available'));
const userRowClass = (item: OrgItem) => ({
	'flex min-h-[52px] items-center gap-2 border-b border-gray-100 px-3.5 dark:border-gray-700': true,
	'bg-primary-light-9': isSelected(item),
	'text-gray-400 dark:text-gray-500': isAlreadyOpen(item),
});

const applyTreeData = (data: OrgTreeData) => {
	departmentPath.value = (data.titleDepartments ?? []).map(normalizeDepartment);
	users.value = (data.employees ?? []).map(normalizeUser);
	currentPage.value = 1;
};

const loadDepartmentTree = async () => {
	const { data } = await deptTree();
	departmentTree.value = (data ?? []) as DepartmentTreeNode[];
};

const loadDepartment = async (deptId: OrgItem['id'] = 0) => {
	loading.value = true;
	try {
		const { data } = await orgTree('user', Number(deptId));
		currentDeptId.value = deptId;
		applyTreeData((data ?? {}) as OrgTreeData);
	} finally {
		loading.value = false;
	}
};

const searchUsers = useDebounceFn(async () => {
	const value = keyword.value.trim();
	if (!value) {
		if (mode.value === 'dept') await loadDepartment(currentDeptId.value);
		else users.value = [];
		return;
	}

	loading.value = true;
	try {
		const { data } = await orgTreeSearcheUser({ username: value });
		users.value = ((data ?? []) as OrgItem[]).map(normalizeUser);
		currentPage.value = 1;
	} finally {
		loading.value = false;
	}
}, 300);

const changeMode = async (value: string | number) => {
	mode.value = String(value) as PickerMode;
	keyword.value = '';
	if (mode.value === 'dept') await loadDepartment(0);
	else {
		departmentPath.value = [];
		users.value = [];
		currentPage.value = 1;
	}
};

const toggleUser = (item: OrgItem, checked: boolean) => {
	if (isAlreadyOpen(item)) return;
	if (checked && !isSelected(item)) {
		selectedUsers.value = [
			...selectedUsers.value,
			{
				...item,
				departmentName: keyword.value.trim() ? '' : currentDepartmentName.value,
			},
		];
		return;
	}
	if (!checked) selectedUsers.value = selectedUsers.value.filter((selected) => String(selected.id) !== String(item.id));
};

const toggleCurrentPage = (checked: boolean) => {
	const pageIds = new Set(selectablePageUsers.value.map((item) => String(item.id)));
	if (!checked) {
		selectedUsers.value = selectedUsers.value.filter((item) => !pageIds.has(String(item.id)));
		return;
	}

	const additions = selectablePageUsers.value
		.filter((item) => !selectedIdSet.value.has(String(item.id)))
		.map((item) => ({ ...item, departmentName: keyword.value.trim() ? '' : currentDepartmentName.value }));
	selectedUsers.value = [...selectedUsers.value, ...additions];
};

watch(
	() => props.disabledUsernames,
	() => {
		selectedUsers.value = selectedUsers.value.filter((item) => !isAlreadyOpen(item));
	},
	{ immediate: true }
);

loadDepartmentTree();
loadDepartment();
</script>

<template>
	<div v-loading="loading" class="flex h-full min-h-0 min-w-0 flex-col overflow-hidden bg-white dark:bg-gray-900">
		<div class="px-5 pb-2 pt-4">
			<el-input
				v-model="keyword"
				class="picker-search"
				clearable
				:placeholder="t('aiGatewayUi.searchUsernameOrDepartment')"
				@input="searchUsers"
				@clear="searchUsers"
			>
				<template #prefix
					><el-icon><Search /></el-icon
				></template>
			</el-input>
		</div>

		<el-tabs v-model="mode" class="picker-tabs px-5" @tab-change="changeMode">
			<el-tab-pane :label="t('aiGatewayUi.byDepartment')" name="dept" />
			<el-tab-pane :label="t('aiGatewayUi.byUser')" name="user" />
		</el-tabs>

		<div class="flex min-h-0 flex-1 overflow-hidden border-t border-gray-100 dark:border-gray-700">
			<aside
				v-if="mode === 'dept'"
				class="dept-tree w-[190px] shrink-0 overflow-x-hidden overflow-y-auto border-r border-gray-100 bg-gray-50 p-2.5 dark:border-gray-700 dark:bg-gray-800/60 max-[860px]:w-[150px]"
				:aria-label="t('aiGatewayUi.departments')"
			>
				<el-tree
					:data="visibleDepartmentTree"
					node-key="id"
					default-expand-all
					highlight-current
					:current-node-key="currentDeptId"
					:expand-on-click-node="false"
					:props="{ children: 'children', label: 'name' }"
					@node-click="loadDepartment($event.id)"
				>
					<template #default="{ data }">
						<span class="flex min-w-0 flex-1 items-center gap-2">
							<el-icon><OfficeBuilding /></el-icon>
							<span class="min-w-0 flex-1 truncate" :title="data.name">{{ data.name }}</span>
						</span>
					</template>
				</el-tree>
			</aside>

			<section class="flex min-h-0 min-w-0 flex-1 flex-col" :aria-label="t('aiGatewayUi.userList')">
				<div class="flex h-11 items-center gap-2 border-b border-gray-100 px-3.5 text-[13px] text-gray-500 dark:border-gray-700 dark:text-gray-400">
					<span class="w-[22px] shrink-0">
						<el-checkbox :model-value="allPageSelected" :indeterminate="somePageSelected" @change="toggleCurrentPage" />
					</span>
					<span class="min-w-0 flex-1">{{ t('aiGatewayUi.username') }}</span>
					<span class="min-w-0 flex-[1.25] truncate max-[860px]:hidden">{{ t('aiGatewayUi.department') }}</span>
					<span class="w-[52px] shrink-0">{{ t('aiGatewayUi.status') }}</span>
				</div>

				<div v-if="pagedUsers.length" class="min-h-0 flex-1 overflow-x-hidden overflow-y-auto">
					<div v-for="item in pagedUsers" :key="item.id" :class="userRowClass(item)">
						<span class="w-[22px] shrink-0">
							<el-checkbox :model-value="isSelected(item)" :disabled="isAlreadyOpen(item)" @change="toggleUser(item, Boolean($event))" />
						</span>
						<span class="min-w-0 flex-1 truncate" :title="item.name">{{ item.name }}</span>
						<span class="min-w-0 flex-[1.25] truncate max-[860px]:hidden" :title="currentDepartmentName">{{
							keyword.trim() ? t('aiGatewayUi.searchResults') : currentDepartmentName
						}}</span>
						<span
							class="w-[52px] shrink-0 text-[13px]"
							:class="isAlreadyOpen(item) ? 'text-gray-400 dark:text-gray-500' : 'text-green-600 dark:text-green-400'"
							>{{ userStatusText(item) }}</span
						>
					</div>
				</div>

				<div v-else class="flex min-h-[240px] flex-1 items-center justify-center gap-2 text-[13px] text-gray-400 dark:text-gray-500">
					<el-icon><Search /></el-icon>
					<span>{{ mode === 'user' && !keyword.trim() ? t('aiGatewayUi.enterAUsernameToSearch') : t('aiGatewayUi.noUsersInTheCurrentScope') }}</span>
				</div>

				<div v-if="users.length" class="flex min-h-12 items-center justify-end border-t border-gray-100 px-3.5 dark:border-gray-700">
					<el-pagination
						v-model:current-page="currentPage"
						size="small"
						background
						layout="total, prev, pager, next"
						:page-size="pageSize"
						:total="users.length"
					/>
				</div>
			</section>
		</div>
	</div>
</template>

<style scoped>
.picker-search :deep(.el-input__wrapper) {
	min-height: 38px;
}

.picker-tabs :deep(.el-tabs__header) {
	margin-bottom: 0;
}

.picker-tabs :deep(.el-tabs__content) {
	display: none;
}

.dept-tree :deep(.el-tree) {
	background: transparent;
	color: var(--el-text-color-regular);
}

.dept-tree :deep(.el-tree-node__content) {
	height: 36px;
	border-radius: 4px;
}

.dept-tree :deep(.el-tree-node__content:hover),
.dept-tree :deep(.el-tree-node.is-current > .el-tree-node__content) {
	background: var(--el-color-primary-light-9);
	color: var(--el-color-primary);
}
</style>
