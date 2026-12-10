export type DataTableRow = Record<string, any>;
export type DataTableRowKey = string | number;
export type DataTableSelectionMode = 'none' | 'single' | 'multiple';
export type DataTableValue = DataTableRowKey | DataTableRowKey[] | null;
export type DataTableFixed = '' | 'left' | 'right';
export type DataTableAlign = 'left' | 'center' | 'right';
export type DataTableSize = 'large' | 'default' | 'small';
export type DataTableSortOrder = 'ascending' | 'descending' | null;

export interface DataTableColumn {
	prop: string;
	label: string;
	width?: string | number;
	minWidth?: string | number;
	align?: DataTableAlign;
	fixed?: DataTableFixed;
	showOverflowTooltip?: boolean;
	sortable?: boolean;
	hidden?: boolean;
	formatter?: string | Function;
}

export interface DataTableAction {
	action: string;
	label: string;
	type?: '' | 'primary' | 'success' | 'warning' | 'danger' | 'info';
	icon?: string;
	plain?: boolean;
	link?: boolean;
	confirmText?: string;
	hidden?: boolean;
}

export interface DataTableQueryMapping {
	formField: string;
	queryKey: string;
}

export interface DataTableRequestConfig {
	action?: string;
	method?: 'GET' | 'POST';
	headers?: Record<string, any>;
	query?: Record<string, any>;
	data?: Record<string, any>;
	dataType?: 'json' | 'formData';
	parse?: string | Function;
	beforeFetch?: string | Function;
	onError?: string | Function;
	[key: string]: any;
}

export interface DataTableResponseMapping {
	recordsPath: string;
	totalPath: string;
	currentPath: string;
	sizePath: string;
	codePath: string;
	messagePath: string;
	successCode: string | number;
}

export interface DataTableRemotePage {
	records: DataTableRow[];
	total: number;
	current: number;
	size: number;
}

export interface DataTableFormApi {
	fetch: (config: DataTableRequestConfig) => Promise<any>;
	getValue: (field: string) => any;
	on?: (event: string, handler: (...args: any[]) => void) => void;
	off?: (event: string, handler: (...args: any[]) => void) => void;
}

export interface DataTableFormCreateInject {
	api: DataTableFormApi;
	form: {
		parseFn: (value: any) => any;
	};
	rule?: Record<string, any>;
	self?: Record<string, any>;
	preview?: boolean;
}

export interface DataTableProps {
	modelValue?: DataTableValue;
	formCreateInject?: DataTableFormCreateInject;
	columns?: DataTableColumn[];
	dataMode?: 'static' | 'remote';
	data?: DataTableRow[];
	request?: DataTableRequestConfig;
	/** @deprecated 仅用于回显历史规则，新配置请在 request.query 中使用 {{ 字段ID }}。 */
	queryMappings?: DataTableQueryMapping[];
	recordsPath?: string;
	totalPath?: string;
	currentPath?: string;
	sizePath?: string;
	codePath?: string;
	messagePath?: string;
	successCode?: string | number;
	selectionMode?: DataTableSelectionMode;
	rowKey?: string;
	autoLoad?: boolean;
	paginationEnabled?: boolean;
	pageSize?: number;
	pageSizes?: number[];
	paginationLayout?: string;
	paginationBackground?: boolean;
	hideOnSinglePage?: boolean;
	actions?: DataTableAction[];
	operationTitle?: string;
	operationWidth?: string | number;
	operationFixed?: DataTableFixed;
	operationHidden?: boolean;
	height?: string | number;
	size?: DataTableSize;
	emptyText?: string;
	showIndex?: boolean;
	indexTitle?: string;
	indexWidth?: string | number;
	stripe?: boolean;
	border?: boolean;
	/** 禁用行选择与操作按钮；分页保持可用，便于只读浏览全部数据。 */
	disabled?: boolean;
	currentParam?: string;
	sizeParam?: string;
	sortPropParam?: string;
	sortOrderParam?: string;
}

export const DATA_TABLE_COMPONENT_NAME = 'FrameDataTable';
export const DATA_TABLE_COLUMNS_EDITOR_NAME = 'FrameDataTableColumnsEditor';
export const DATA_TABLE_ACTIONS_EDITOR_NAME = 'FrameDataTableActionsEditor';
export const DATA_TABLE_FETCH_CONFIG_NAME = 'FrameDataTableFetchConfig';

export const DEFAULT_RESPONSE_MAPPING: DataTableResponseMapping = {
	recordsPath: 'data.records',
	totalPath: 'data.total',
	currentPath: 'data.current',
	sizePath: 'data.size',
	codePath: 'code',
	messagePath: 'msg',
	successCode: 0,
};
