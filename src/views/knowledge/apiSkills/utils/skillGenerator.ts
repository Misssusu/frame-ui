import type { FlatParameter } from './openApiParser';

/**
 * 编辑的描述数据
 */
export interface EditedDescription {
	apiSummary?: string;
	paramDescriptions?: Record<string, string>;
	paramFields?: FlatParameter[];
}
