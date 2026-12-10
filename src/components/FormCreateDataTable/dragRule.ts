import type { DragRule } from '@form-create/designer';
import { DATA_TABLE_ACTIONS_EDITOR_NAME, DATA_TABLE_COLUMNS_EDITOR_NAME, DATA_TABLE_COMPONENT_NAME, DATA_TABLE_FETCH_CONFIG_NAME } from './types';

let fieldSequence = 0;
const createFieldName = () => `DataTable${Date.now().toString(36)}${(fieldSequence += 1).toString(36)}`;

const createStaticMockData = () => [
	{ id: 1, name: '示例数据 1' },
	{ id: 2, name: '示例数据 2' },
	{ id: 3, name: '示例数据 3' },
];

const makeStaticDataRule = () => ({
	type: 'Struct',
	field: 'data',
	title: '静态数据',
	value: createStaticMockData(),
	props: {
		title: '编辑静态表格数据',
		defaultValue: createStaticMockData(),
		validate: (value: unknown) => Array.isArray(value),
	},
});

const makeRemoteDataRules = () => [
	{
		type: DATA_TABLE_FETCH_CONFIG_NAME,
		field: 'request',
		title: '远程请求',
		value: {},
		props: { to: 'request' },
	},
	{
		type: 'elCollapse',
		field: '__dataTableInterfaceAdapter',
		value: [],
		native: true,
		style: { width: '100%' },
		children: [
			{
				type: 'elCollapseItem',
				props: { title: '接口适配', name: 'interfaceMapping' },
				children: [
					{ type: 'input', field: 'recordsPath', title: '行数据路径', value: 'data.records' },
					{ type: 'input', field: 'totalPath', title: '总数路径', value: 'data.total' },
					{ type: 'input', field: 'currentPath', title: '当前页路径', value: 'data.current' },
					{ type: 'input', field: 'sizePath', title: '每页数量路径', value: 'data.size' },
					{ type: 'input', field: 'codePath', title: '状态码路径', value: 'code' },
					{ type: 'input', field: 'messagePath', title: '错误信息路径', value: 'msg' },
					{ type: 'ValueInput', field: 'successCode', title: '成功状态码', value: 0 },
					{ type: 'input', field: 'currentParam', title: '当前页参数名', value: 'current' },
					{ type: 'input', field: 'sizeParam', title: '每页数量参数名', value: 'size' },
					{ type: 'input', field: 'sortPropParam', title: '排序字段参数名', value: 'prop' },
					{ type: 'input', field: 'sortOrderParam', title: '排序方向参数名', value: 'order' },
				],
			},
		],
	},
];

const makePaginationRules = () => [
	{
		type: 'inputNumber',
		field: 'pageSize',
		title: '默认每页数量',
		value: 10,
		props: { min: 1, max: 1000 },
	},
	{
		type: 'Struct',
		field: 'pageSizes',
		title: '可选分页数量',
		value: [1, 10, 20, 50, 100, 200],
		props: {
			defaultValue: [1, 10, 20, 50, 100, 200],
			validate: (value: unknown) => Array.isArray(value),
		},
	},
	{
		type: 'input',
		field: 'paginationLayout',
		title: '分页布局',
		value: 'total, sizes, prev, pager, next, jumper',
	},
	{ type: 'switch', field: 'paginationBackground', title: '分页按钮背景', value: true },
	{ type: 'switch', field: 'hideOnSinglePage', title: '仅一页时隐藏', value: false },
];

const makePaginationConfigRule = () => ({
	type: 'elCollapse',
	field: '__dataTablePaginationConfig',
	value: [],
	native: true,
	style: { width: '100%' },
	children: [
		{
			type: 'elCollapseItem',
			props: { title: '分页配置', name: 'paginationConfig' },
			children: [
				{
					type: 'switch',
					field: 'paginationEnabled',
					title: '显示分页',
					value: true,
					control: [{ value: true, rule: makePaginationRules() }],
				},
			],
		},
	],
});

const makeOperationConfigRule = () => ({
	type: 'elCollapse',
	field: '__dataTableOperationConfig',
	value: [],
	native: true,
	style: { width: '100%' },
	children: [
		{
			type: 'elCollapseItem',
			props: { title: '操作列配置', name: 'operationConfig' },
			children: [
				{ type: DATA_TABLE_ACTIONS_EDITOR_NAME, field: 'actions', title: '操作按钮' },
				{ type: 'input', field: 'operationTitle', title: '操作列标题', value: '操作' },
				{ type: 'input', field: 'operationWidth', title: '操作列宽度', value: 160 },
				{
					type: 'select',
					field: 'operationFixed',
					title: '操作列固定位置',
					value: 'right',
					options: [
						{ label: '不固定', value: '' },
						{ label: '左侧', value: 'left' },
						{ label: '右侧', value: 'right' },
					],
				},
				{ type: 'switch', field: 'operationHidden', title: '隐藏操作列', value: false },
			],
		},
	],
});

const makeTableStyleConfigRule = () => ({
	type: 'elCollapse',
	field: '__dataTableStyleConfig',
	value: [],
	native: true,
	style: { width: '100%' },
	children: [
		{
			type: 'elCollapseItem',
			props: { title: '表格样式', name: 'tableStyleConfig' },
			children: [
				{
					type: 'select',
					field: 'size',
					title: '尺寸',
					value: 'default',
					options: [
						{ label: '大', value: 'large' },
						{ label: '默认', value: 'default' },
						{ label: '小', value: 'small' },
					],
				},
				{ type: 'input', field: 'emptyText', title: '空数据文本', value: '暂无数据' },
				{ type: 'input', field: 'height', title: '高度', value: 500 },
				{ type: 'switch', field: 'showIndex', title: '显示行号', value: false },
				{ type: 'input', field: 'indexTitle', title: '行号列标题', value: '序号' },
				{ type: 'input', field: 'indexWidth', title: '行号列宽度', value: 70 },
				{ type: 'switch', field: 'stripe', title: '显示斑马纹', value: false },
				{ type: 'switch', field: 'border', title: '显示边框', value: true },
			],
		},
	],
});

export const createDataSelectorTableRule = (): DragRule => ({
	menu: 'biz',
	icon: 'icon-data-table',
	label: '数据表格',
	name: DATA_TABLE_COMPONENT_NAME,
	input: true,
	mask: true,
	inside: false,
	languageKey: [],
	validate: ['string', 'number', 'array'],
	event: [
		{ name: 'selectionChange', info: '选择值变化，参数为选择值和当前页已选行' },
		{ name: 'action', info: '操作按钮点击，参数为动作标识、行数据、行号和按钮配置' },
		{ name: 'load', info: '远程数据加载成功，参数为行数据、总数和原始响应' },
		{ name: 'loadError', info: '远程数据加载失败，参数为错误对象' },
	],
	rule() {
		return {
			type: DATA_TABLE_COMPONENT_NAME,
			field: createFieldName(),
			title: '数据表格',
			info: '',
			$required: false,
			props: {
				columns: [
					{ prop: 'id', label: 'ID', width: 120, showOverflowTooltip: true },
					{ prop: 'name', label: '名称', minWidth: 180, showOverflowTooltip: true },
				],
				dataMode: 'static',
				data: createStaticMockData(),
				request: {},
				recordsPath: 'data.records',
				totalPath: 'data.total',
				currentPath: 'data.current',
				sizePath: 'data.size',
				codePath: 'code',
				messagePath: 'msg',
				successCode: 0,
				selectionMode: 'none',
				rowKey: 'id',
				autoLoad: true,
				paginationEnabled: true,
				pageSize: 10,
				pageSizes: [1, 10, 20, 50, 100, 200],
				paginationLayout: 'total, sizes, prev, pager, next, jumper',
				paginationBackground: true,
				hideOnSinglePage: false,
				actions: [],
				operationTitle: '操作',
				operationWidth: 160,
				operationFixed: 'right',
				operationHidden: false,
				height: 500,
				size: 'default',
				emptyText: '暂无数据',
				showIndex: false,
				indexTitle: '序号',
				indexWidth: 70,
				stripe: false,
				border: true,
				disabled: false,
				currentParam: 'current',
				sizeParam: 'size',
				sortPropParam: 'prop',
				sortOrderParam: 'order',
			},
		};
	},
	props() {
		return [
			{
				type: 'select',
				field: 'dataMode',
				title: '表格数据',
				value: 'static',
				options: [
					{ label: '静态数据', value: 'static' },
					{ label: '远程数据', value: 'remote' },
				],
				props: { clearable: false },
				control: [
					{ value: 'static', rule: [makeStaticDataRule()] },
					{ value: 'remote', rule: makeRemoteDataRules() },
				],
			},
			{ type: DATA_TABLE_COLUMNS_EDITOR_NAME, field: 'columns', title: '表格管理' },
			{
				type: 'select',
				field: 'selectionMode',
				title: '选择模式',
				value: 'none',
				options: [
					{ label: '仅展示', value: 'none' },
					{ label: '单选', value: 'single' },
					{ label: '多选', value: 'multiple' },
				],
				props: { clearable: false },
			},
			{ type: 'input', field: 'rowKey', title: '行数据的 Key', value: 'id' },
			{ type: 'switch', field: 'autoLoad', title: '创建时自动初始化', value: true },
			makeOperationConfigRule(),
			makePaginationConfigRule(),
			makeTableStyleConfigRule(),
			{ type: 'switch', field: 'disabled', title: '禁用选择', value: false },
		];
	},
});
