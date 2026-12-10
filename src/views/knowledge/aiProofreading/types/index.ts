import type { AiProofreadingApi as AiProofreadingNs } from '/@/api/knowledge/aiProofreading';
import type { SummaryCardTemplate } from '../constants';

export type ProofreadHandleStatus = 'PENDING' | 'APPLIED' | 'IGNORED' | 'MANUAL' | 'AFFECTED';
export type ProofreadAnchorStatus = 'LOCATED' | 'UNRESOLVED';

export type ProofreadingHit = {
	id: string;
	jobId?: string;
	category: SummaryCardTemplate['key'];
	title: string;
	description: string;
	changeTo?: string;
	suggestion?: string;
	text: string;
	blockId?: string;
	blockOrder?: number;
	startOffset?: number;
	endOffset?: number;
	contextBefore?: string;
	contextAfter?: string;
	anchorStatus: ProofreadAnchorStatus;
	handleStatus: ProofreadHandleStatus;
	handledTime?: string;
};

export type ProofreadingIssueGroup = {
	id: string;
	category: SummaryCardTemplate['key'];
	title: string;
	description: string;
	changeTo?: string;
	suggestion?: string;
	text: string;
	hits: ProofreadingHit[];
	firstBlockOrder: number;
	firstOffset: number;
};

// 保留旧名称，供同目录的渐进迁移代码使用。
export type ProofreadingIssue = ProofreadingHit;

export type ProofreadDimensionNode = AiProofreadingNs.DimensionNode;
export type DimensionCheckState = Record<string, boolean>;
export type DimensionSelectionState = 'checked' | 'indeterminate' | 'unchecked';

export type ProofreadJobStatusSnapshot = {
	jobId: string;
	jobStatus: string;
	roundNo?: number;
	finishTime?: string;
	error?: string;
	processInfo?: string;
};

export type SelectedDimensionPayload = AiProofreadingNs.DimensionSelection;

export type WorkingStateSaveStatus = 'idle' | 'saving' | 'saved' | 'error';
