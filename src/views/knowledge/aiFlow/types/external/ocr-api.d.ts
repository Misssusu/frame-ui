import type { ApiResponse } from './api';

export interface OcrRecord {
	id: string | number;
	ocrTitle?: string;
	ocrMarked?: string | { markerList?: Array<{ name?: string; type?: string; description?: string }> };
	[key: string]: unknown;
}

export interface OcrCollection extends Array<OcrRecord> {
	records?: OcrRecord[];
}

export function fetchList(query?: Record<string, unknown>): Promise<ApiResponse<OcrCollection>>;
