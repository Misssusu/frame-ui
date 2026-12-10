import type {
	DataTableRemotePage,
	DataTableResponseMapping,
	DataTableRow,
	DataTableRowKey,
	DataTableSelectionMode,
	DataTableSortOrder,
	DataTableValue,
} from './types';

const isObject = (value: unknown): value is Record<string, any> => value !== null && typeof value === 'object';

const EXACT_FORM_FIELD_TEMPLATE = /^\s*\{\{\s*([^{}]+?)\s*\}\}\s*$/;
const FORM_FIELD_TEMPLATE = /\{\{\s*([^{}]+?)\s*\}\}/g;

const stringifyTemplateValue = (value: unknown): string => {
	if (value === null || value === undefined) return '';
	if (typeof value === 'object') return JSON.stringify(value);
	return String(value);
};

export const getFormFieldTemplates = (query: Record<string, any>): string[] => {
	const fields = Object.values(query).flatMap((value) => {
		if (typeof value !== 'string') return [];
		return Array.from(value.matchAll(FORM_FIELD_TEMPLATE), (match) => match[1].trim()).filter(Boolean);
	});
	return Array.from(new Set(fields));
};

export const resolveFormFieldTemplates = (query: Record<string, any>, getValue?: (field: string) => any): Record<string, any> => {
	if (!getValue) return { ...query };

	return Object.entries(query).reduce<Record<string, any>>((resolved, [key, value]) => {
		if (typeof value !== 'string') {
			resolved[key] = value;
			return resolved;
		}

		const exactMatch = value.match(EXACT_FORM_FIELD_TEMPLATE);
		if (exactMatch) {
			resolved[key] = getValue(exactMatch[1].trim());
			return resolved;
		}

		resolved[key] = value.replace(FORM_FIELD_TEMPLATE, (_, field: string) => stringifyTemplateValue(getValue(field.trim())));
		return resolved;
	}, {});
};

export const getByPath = (source: unknown, path: string): any => {
	if (!path) return source;

	return path
		.replace(/\[(\w+)\]/g, '.$1')
		.split('.')
		.filter(Boolean)
		.reduce<any>((value, key) => (value == null ? undefined : value[key]), source);
};

export const toNumber = (value: unknown, fallback = 0): number => {
	const parsed = Number(value);
	return Number.isFinite(parsed) ? parsed : fallback;
};

export const normalizePageSize = (value: unknown, fallback = 10): number => {
	const parsed = Math.trunc(toNumber(value, fallback));
	return parsed > 0 ? parsed : fallback;
};

export const normalizeRowKeys = (value: unknown): DataTableRowKey[] => {
	const values = Array.isArray(value) ? value : value === null || value === undefined || value === '' ? [] : [value];
	return Array.from(new Set(values.filter((item): item is DataTableRowKey => typeof item === 'string' || typeof item === 'number')));
};

export const emptySelectionValue = (mode: DataTableSelectionMode): DataTableValue => (mode === 'multiple' ? [] : null);

export const normalizeRemotePage = (
	response: unknown,
	mapping: DataTableResponseMapping,
	fallback: { current: number; size: number }
): DataTableRemotePage => {
	if (mapping.codePath) {
		const code = getByPath(response, mapping.codePath);
		if (code !== undefined && String(code) !== String(mapping.successCode)) {
			const message = getByPath(response, mapping.messagePath);
			throw new Error(typeof message === 'string' && message ? message : `远程数据加载失败（code: ${String(code)}）`);
		}
	}

	const records = getByPath(response, mapping.recordsPath);
	const normalizedRecords = Array.isArray(records) ? records.filter(isObject) : [];

	return {
		records: normalizedRecords,
		total: Math.max(0, toNumber(getByPath(response, mapping.totalPath), normalizedRecords.length)),
		current: Math.max(1, Math.trunc(toNumber(getByPath(response, mapping.currentPath), fallback.current))),
		size: normalizePageSize(getByPath(response, mapping.sizePath), fallback.size),
	};
};

const compareValues = (left: unknown, right: unknown): number => {
	if (left === right) return 0;
	if (left === null || left === undefined) return -1;
	if (right === null || right === undefined) return 1;
	if (typeof left === 'number' && typeof right === 'number') return left - right;
	return String(left).localeCompare(String(right), 'zh-CN', { numeric: true });
};

export const sortRows = (rows: DataTableRow[], prop: string, order: DataTableSortOrder): DataTableRow[] => {
	if (!prop || !order) return [...rows];
	const direction = order === 'ascending' ? 1 : -1;
	return [...rows].sort((left, right) => compareValues(getByPath(left, prop), getByPath(right, prop)) * direction);
};
