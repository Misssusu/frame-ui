import type { IOrchestrationItem } from './api';

export interface BasicTableProps {
	queryForm?: Record<string, unknown>;
	dataList?: IOrchestrationItem[];
	pagination?: Record<string, unknown>;
	pageList?: (query?: Record<string, unknown>) => Promise<unknown>;
	dataListLoading?: boolean;
	[key: string]: unknown;
}

export interface TableApi {
	getDataList(): Promise<void>;
	currentChangeHandle(page: number): void;
	sizeChangeHandle(size: number): void;
}

export function useTable(options: BasicTableProps): TableApi;
