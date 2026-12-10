import { i18n } from '/@/i18n';
import type { ReportSourceInput } from '/@/api/knowledge/aiDataReport';

export type ReportRow = NonNullable<ReportSourceInput['rows']>[number];
export type ReportChartOption = NonNullable<ReportSourceInput['chartOption']>;

/** 与后端 AiChartTypeEnums 编码对齐 */
export const AiChartTypeCode = {
	LINE: '1',
	PIE: '2',
	BAR: '3',
} as const;

export type AiChartTypeCodeValue = (typeof AiChartTypeCode)[keyof typeof AiChartTypeCode];

const AI_CHART_TYPE_CODES: AiChartTypeCodeValue[] = [AiChartTypeCode.LINE, AiChartTypeCode.PIE, AiChartTypeCode.BAR];

const MAX_ROWS = 200;
const MAX_COLUMNS = 30;

const markdownCells = (line: string) => {
	const value = line.trim();
	if (!value.startsWith('|')) return [];
	return value
		.replace(/^\|/, '')
		.replace(/\|$/, '')
		.split('|')
		.map((item) => item.trim());
};

export const markdownTableRows = (markdown: string): ReportRow[] => {
	const lines = markdown.split(/\r?\n/);
	for (let index = 0; index < lines.length - 1; index += 1) {
		const headers = markdownCells(lines[index]).slice(0, MAX_COLUMNS);
		const separators = markdownCells(lines[index + 1]).slice(0, MAX_COLUMNS);
		if (!headers.length || headers.length !== separators.length) continue;
		if (!separators.every((item) => /^:?-{3,}:?$/.test(item))) continue;

		const rows: ReportRow[] = [];
		for (let rowIndex = index + 2; rowIndex < lines.length && rows.length < MAX_ROWS; rowIndex += 1) {
			const values = markdownCells(lines[rowIndex]);
			if (!values.length) break;
			const row: ReportRow = {};
			headers.forEach((header, columnIndex) => {
				row[header || i18n.global.t('aiChatUi.columnP0', { p0: columnIndex + 1 })] = values[columnIndex] ?? '';
			});
			rows.push(row);
		}
		return rows;
	}
	return [];
};

const normalizeChartValue = (value: unknown): string | number | null => {
	if (typeof value === 'string' || typeof value === 'number') return value;
	if (value == null) return null;
	if (typeof value === 'object' && 'value' in value) {
		return normalizeChartValue((value as { value?: unknown }).value);
	}
	return String(value);
};

const datasetRows = (chartOption: Record<string, any>): ReportRow[] => {
	const source = chartOption.dataset?.source;
	if (!Array.isArray(source) || source.length === 0) return [];
	if (source.every((item) => item && typeof item === 'object' && !Array.isArray(item))) {
		return source.slice(0, MAX_ROWS).map((item) => {
			const row: ReportRow = {};
			Object.entries(item)
				.slice(0, MAX_COLUMNS)
				.forEach(([key, value]) => {
					row[key] = normalizeChartValue(value);
				});
			return row;
		});
	}
	if (!Array.isArray(source[0])) return [];
	const headers = source[0]
		.slice(0, MAX_COLUMNS)
		.map((item: unknown, index: number) => String(item || i18n.global.t('aiChatUi.columnP0', { p0: index + 1 })));
	return source.slice(1, MAX_ROWS + 1).map((values: unknown[]) => {
		const row: ReportRow = {};
		headers.forEach((header: string, index: number) => {
			row[header] = normalizeChartValue(values[index]);
		});
		return row;
	});
};

export const chartOptionRows = (chartOption?: Record<string, any> | null): ReportRow[] => {
	if (!chartOption) return [];
	const fromDataset = datasetRows(chartOption);
	if (fromDataset.length > 0) return fromDataset;

	const series = Array.isArray(chartOption.series) ? chartOption.series : chartOption.series ? [chartOption.series] : [];
	const pieSeries = series.find((item: any) => item?.type === 'pie' && Array.isArray(item.data));
	if (pieSeries) {
		return pieSeries.data.slice(0, MAX_ROWS).map((item: any, index: number) => ({
			名称: String(item?.name ?? i18n.global.t('aiChatUi.dataP0', { p0: index + 1 })),
			数值: normalizeChartValue(item),
		}));
	}

	const axis = Array.isArray(chartOption.xAxis) ? chartOption.xAxis[0] : chartOption.xAxis;
	const labels = Array.isArray(axis?.data) ? axis.data : [];
	if (!labels.length || !series.length) return [];
	return labels.slice(0, MAX_ROWS).map((label: unknown, rowIndex: number) => {
		const row: ReportRow = { 分类: normalizeChartValue(label) };
		series.slice(0, MAX_COLUMNS - 1).forEach((item: any, seriesIndex: number) => {
			const values = Array.isArray(item?.data) ? item.data : [];
			row[String(item?.name || i18n.global.t('aiChatUi.seriesP0', { p0: seriesIndex + 1 }))] = normalizeChartValue(values[rowIndex]);
		});
		return row;
	});
};

export const reportRows = (answer: string, chartOption?: Record<string, any> | null) => {
	const markdownRows = markdownTableRows(answer);
	return markdownRows.length > 0 ? markdownRows : chartOptionRows(chartOption);
};

export const freezeReportChartOption = (chartOption?: Record<string, any> | null): ReportChartOption | undefined => {
	if (!chartOption) return undefined;
	try {
		return JSON.parse(JSON.stringify(chartOption)) as ReportChartOption;
	} catch {
		return undefined;
	}
};

export const normalizeReportRecordId = (messageKey?: string | null) => {
	const value = String(messageKey || '').replace(/-[qa]$/, '');
	return /^\d+$/.test(value) ? value : '';
};

export const inferReportChartType = (chartType?: string | null, chartOption?: Record<string, any> | null): AiChartTypeCodeValue | undefined => {
	if (chartType && AI_CHART_TYPE_CODES.includes(chartType as AiChartTypeCodeValue)) {
		return chartType as AiChartTypeCodeValue;
	}
	const series = Array.isArray(chartOption?.series) ? chartOption?.series : chartOption?.series ? [chartOption.series] : [];
	const type = series[0]?.type;
	if (type === 'line') return AiChartTypeCode.LINE;
	if (type === 'pie') return AiChartTypeCode.PIE;
	return type === 'bar' ? AiChartTypeCode.BAR : undefined;
};
