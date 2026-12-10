import type { ApiResponse } from './api';

export interface AiDataRecord {
	dataId: string | number;
	datasetName: string;
	dsName?: string;
	[key: string]: unknown;
}

export interface AiDataCollection extends Array<AiDataRecord> {
	records?: AiDataRecord[];
}

export function fetchList(query?: Record<string, unknown>): Promise<ApiResponse<AiDataCollection>>;
