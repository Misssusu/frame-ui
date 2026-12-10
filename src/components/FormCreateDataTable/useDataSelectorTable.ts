import { computed, nextTick, onBeforeUnmount, onMounted, readonly, shallowRef, watch, type ShallowRef } from 'vue';
import { useDebounceFn } from '@vueuse/core';
import { ElMessage, type TableInstance } from 'element-plus';
import {
	DEFAULT_RESPONSE_MAPPING,
	type DataTableColumn,
	type DataTableProps,
	type DataTableResponseMapping,
	type DataTableRow,
	type DataTableRowKey,
	type DataTableSortOrder,
	type DataTableValue,
} from './types';
import {
	emptySelectionValue,
	getByPath,
	getFormFieldTemplates,
	normalizePageSize,
	normalizeRemotePage,
	normalizeRowKeys,
	resolveFormFieldTemplates,
	sortRows,
} from './utils';

interface DataTableEmits {
	(event: 'update:modelValue', value: DataTableValue): void;
	(event: 'change', value: DataTableValue): void;
	(event: 'selectionChange', value: DataTableValue, rows: DataTableRow[]): void;
	(event: 'load', rows: DataTableRow[], total: number, response: unknown): void;
	(event: 'loadError', error: unknown): void;
}

interface UseDataSelectorTableOptions {
	props: Readonly<DataTableProps>;
	emit: DataTableEmits;
	tableRef: ShallowRef<TableInstance | null>;
}

const isPromise = (value: unknown): value is Promise<unknown> => Boolean(value && typeof (value as Promise<unknown>).then === 'function');

export const useDataSelectorTable = ({ props, emit, tableRef }: UseDataSelectorTableOptions) => {
	const remoteRows = shallowRef<DataTableRow[]>([]);
	const remoteTotal = shallowRef(0);
	const currentPage = shallowRef(1);
	const currentPageSize = shallowRef(normalizePageSize(props.pageSize, 10));
	const loading = shallowRef(false);
	const sortProp = shallowRef('');
	const sortOrder = shallowRef<DataTableSortOrder>(null);
	const selectedKeys = shallowRef(new Set<DataTableRowKey>(normalizeRowKeys(props.modelValue)));
	const syncingSelection = shallowRef(false);
	const formatterCache = new Map<string | Function, Function | null>();
	let requestSequence = 0;
	let unmounted = false;
	const queryListeners = new Map<string, (...args: any[]) => void>();

	const visibleColumns = computed(() => (props.columns || []).filter((column) => column && column.hidden !== true && column.prop));
	const visibleActions = computed(() => (props.actions || []).filter((action) => action && action.hidden !== true && action.action));
	const isRemote = computed(() => props.dataMode === 'remote');
	const staticRows = computed(() => sortRows(Array.isArray(props.data) ? props.data : [], sortProp.value, sortOrder.value));
	const total = computed(() => (isRemote.value ? remoteTotal.value : staticRows.value.length));
	const rows = computed(() => {
		if (isRemote.value) return remoteRows.value;
		if (props.paginationEnabled === false) return staticRows.value;
		const start = (currentPage.value - 1) * currentPageSize.value;
		return staticRows.value.slice(start, start + currentPageSize.value);
	});
	const selectedCount = computed(() => selectedKeys.value.size);
	const responseMapping = computed<DataTableResponseMapping>(() => ({
		recordsPath: props.recordsPath || DEFAULT_RESPONSE_MAPPING.recordsPath,
		totalPath: props.totalPath || DEFAULT_RESPONSE_MAPPING.totalPath,
		currentPath: props.currentPath || DEFAULT_RESPONSE_MAPPING.currentPath,
		sizePath: props.sizePath || DEFAULT_RESPONSE_MAPPING.sizePath,
		codePath: props.codePath ?? DEFAULT_RESPONSE_MAPPING.codePath,
		messagePath: props.messagePath ?? DEFAULT_RESPONSE_MAPPING.messagePath,
		successCode: props.successCode ?? DEFAULT_RESPONSE_MAPPING.successCode,
	}));

	const getRowKey = (row: DataTableRow): DataTableRowKey | undefined => {
		const value = getByPath(row, props.rowKey || 'id');
		return typeof value === 'string' || typeof value === 'number' ? value : undefined;
	};

	const selectedRowsOnPage = (): DataTableRow[] =>
		rows.value.filter((row) => {
			const key = getRowKey(row);
			return key !== undefined && selectedKeys.value.has(key);
		});

	const emitSelection = (value: DataTableValue) => {
		selectedKeys.value = new Set(normalizeRowKeys(value));
		emit('update:modelValue', value);
		emit('change', value);
		emit('selectionChange', value, selectedRowsOnPage());
	};

	const restoreMultipleSelection = async () => {
		if (props.selectionMode !== 'multiple' || !tableRef.value) return;
		syncingSelection.value = true;
		await nextTick();
		tableRef.value?.clearSelection();
		rows.value.forEach((row) => {
			const key = getRowKey(row);
			if (key !== undefined && selectedKeys.value.has(key)) tableRef.value?.toggleRowSelection(row, true);
		});
		await nextTick();
		syncingSelection.value = false;
	};

	const clearSelection = () => {
		emitSelection(emptySelectionValue(props.selectionMode || 'none'));
		void restoreMultipleSelection();
	};

	const buildMappedQuery = (): Record<string, any> => {
		const api = props.formCreateInject?.api;
		return (props.queryMappings || []).reduce<Record<string, any>>((query, mapping) => {
			if (mapping?.formField && mapping?.queryKey && api?.getValue) query[mapping.queryKey] = api.getValue(mapping.formField);
			return query;
		}, {});
	};

	const buildRequestConfig = (): Record<string, any> => {
		const request = props.request || {};
		const getFormValue = props.formCreateInject?.api?.getValue ? (field: string) => props.formCreateInject?.api.getValue(field) : undefined;
		const query = {
			...buildMappedQuery(),
			...resolveFormFieldTemplates(request.query || {}, getFormValue),
		};

		if (props.paginationEnabled !== false) {
			query[props.currentParam || 'current'] = currentPage.value;
			query[props.sizeParam || 'size'] = currentPageSize.value;
		}
		if (sortProp.value && sortOrder.value) {
			query[props.sortPropParam || 'prop'] = sortProp.value;
			query[props.sortOrderParam || 'order'] = sortOrder.value;
		}
		return {
			...request,
			headers: resolveFormFieldTemplates(request.headers || {}, getFormValue),
			query,
			data: resolveFormFieldTemplates(request.data || {}, getFormValue),
		};
	};

	const getRequestFormFields = (): string[] => {
		const legacyFields = (props.queryMappings || []).map((mapping) => mapping?.formField).filter((field): field is string => Boolean(field));
		const requestFields = [props.request?.headers, props.request?.query, props.request?.data].flatMap((value) => getFormFieldTemplates(value || {}));
		return Array.from(new Set([...legacyFields, ...requestFields]));
	};

	const load = async (): Promise<void> => {
		if (!isRemote.value) {
			await restoreMultipleSelection();
			return;
		}

		const api = props.formCreateInject?.api;
		if (!api?.fetch || !props.request?.action) {
			remoteRows.value = [];
			remoteTotal.value = 0;
			return;
		}

		const sequence = ++requestSequence;
		loading.value = true;
		try {
			const response = await api.fetch(buildRequestConfig());
			if (sequence !== requestSequence) return;

			const page = normalizeRemotePage(response, responseMapping.value, {
				current: currentPage.value,
				size: currentPageSize.value,
			});
			remoteRows.value = page.records;
			remoteTotal.value = page.total;
			currentPage.value = page.current;
			currentPageSize.value = page.size;
			await restoreMultipleSelection();
			emit('load', page.records, page.total, response);
		} catch (error) {
			if (sequence !== requestSequence) return;
			remoteRows.value = [];
			remoteTotal.value = 0;
			emit('loadError', error);
			ElMessage.error(error instanceof Error ? error.message : '表格数据加载失败');
		} finally {
			if (sequence === requestSequence) loading.value = false;
		}
	};

	const reload = async () => {
		currentPage.value = 1;
		await load();
	};

	const scheduleQueryReload = useDebounceFn(() => {
		if (unmounted || !isRemote.value) return;
		void reload();
	}, 150);

	const removeQueryListeners = () => {
		const api = props.formCreateInject?.api;
		queryListeners.forEach((handler, field) => api?.off?.(`change-${field}`, handler));
		queryListeners.clear();
	};

	const addQueryListeners = () => {
		removeQueryListeners();
		const api = props.formCreateInject?.api;
		if (!isRemote.value || !api?.on) return;
		getRequestFormFields().forEach((field) => {
			const handler = () => scheduleQueryReload();
			queryListeners.set(field, handler);
			api.on?.(`change-${field}`, handler);
		});
	};

	const handleMultipleSelectionChange = (selection: DataTableRow[]) => {
		if (syncingSelection.value || props.disabled || props.selectionMode !== 'multiple') return;
		const nextKeys = new Set(selectedKeys.value);
		rows.value.forEach((row) => {
			const key = getRowKey(row);
			if (key !== undefined) nextKeys.delete(key);
		});
		selection.forEach((row) => {
			const key = getRowKey(row);
			if (key !== undefined) nextKeys.add(key);
		});
		emitSelection(Array.from(nextKeys));
	};

	const handleSingleSelection = (row: DataTableRow) => {
		if (props.disabled || props.selectionMode !== 'single') return;
		const key = getRowKey(row);
		if (key !== undefined) emitSelection(key);
	};

	const handleRowClick = (row: DataTableRow) => {
		if (props.selectionMode === 'single') handleSingleSelection(row);
	};

	const handleCurrentChange = (page: number) => {
		currentPage.value = Math.max(1, page);
		void load();
	};

	const handleSizeChange = (size: number) => {
		currentPageSize.value = normalizePageSize(size, currentPageSize.value);
		currentPage.value = 1;
		void load();
	};

	const handleSortChange = ({ prop, order }: { prop?: string; order?: DataTableSortOrder }) => {
		sortProp.value = prop || '';
		sortOrder.value = order || null;
		currentPage.value = 1;
		void load();
	};

	const formatCell = (row: DataTableRow, column: DataTableColumn, index: number): unknown => {
		const value = getByPath(row, column.prop);
		if (!column.formatter) return value ?? '';

		let formatter = formatterCache.get(column.formatter);
		if (formatter === undefined) {
			try {
				const parsed = typeof column.formatter === 'function' ? column.formatter : props.formCreateInject?.form?.parseFn(column.formatter);
				formatter = typeof parsed === 'function' ? parsed : null;
			} catch {
				formatter = null;
			}
			formatterCache.set(column.formatter, formatter || null);
		}
		if (!formatter) return value ?? '';

		try {
			const result = formatter({
				api: props.formCreateInject?.api,
				rule: props.formCreateInject?.rule,
				self: props.formCreateInject?.self,
				args: [row, column, value, index],
			});
			return isPromise(result) ? value ?? '' : result ?? '';
		} catch {
			return value ?? '';
		}
	};

	watch(
		() => props.modelValue,
		(value) => {
			selectedKeys.value = new Set(normalizeRowKeys(value));
			void restoreMultipleSelection();
		},
		{ deep: true }
	);

	watch(
		() => props.selectionMode,
		() => clearSelection()
	);

	watch(
		() => [props.rowKey, props.dataMode, props.request?.action],
		(next, previous) => {
			if (next.every((value, index) => value === previous[index])) return;
			clearSelection();
			currentPage.value = 1;
			addQueryListeners();
			if (props.dataMode === 'remote' && props.autoLoad !== false) void load();
		}
	);

	watch(
		() => getRequestFormFields().join('|'),
		() => addQueryListeners()
	);

	watch(
		() => props.pageSize,
		(value) => {
			currentPageSize.value = normalizePageSize(value, 10);
			currentPage.value = 1;
		}
	);

	watch(
		() => props.columns,
		() => formatterCache.clear(),
		{ deep: true }
	);

	watch(rows, () => void restoreMultipleSelection(), { flush: 'post' });

	onMounted(() => {
		addQueryListeners();
		if (isRemote.value && props.autoLoad !== false) void load();
		else void restoreMultipleSelection();
	});

	onBeforeUnmount(() => {
		unmounted = true;
		requestSequence += 1;
		removeQueryListeners();
	});

	return {
		rows,
		total,
		loading: readonly(loading),
		currentPage,
		currentPageSize,
		selectedKeys: readonly(selectedKeys),
		selectedCount,
		visibleColumns,
		visibleActions,
		getRowKey,
		formatCell,
		reload,
		clearSelection,
		handleMultipleSelectionChange,
		handleSingleSelection,
		handleRowClick,
		handleCurrentChange,
		handleSizeChange,
		handleSortChange,
	};
};
