import request from '/@/utils/request';

export interface FlowDraft {
	id: string;
	kind: 'DESIGN' | 'APPLICATION';
	flowId: string;
	title: string;
	payload: string;
	revision: number;
	updatedAt: string;
}
const root = '/task/workspace';
export interface FlowDraftQuery {
	kind: FlowDraft['kind'];
	flowId?: string;
	current?: number;
	size?: number;
}
export const listDrafts = (query: FlowDraftQuery) => request<{ records: FlowDraft[]; total: number }>({ url: `${root}/drafts`, params: query });
export const getDraft = (id: string) => request<FlowDraft>({ url: `${root}/drafts/${id}` });
export const saveDraft = (draft: { id?: string; kind: FlowDraft['kind']; flowId: string; title: string; payload: string; revision: number }) =>
	request<FlowDraft>({ url: `${root}/drafts`, method: 'post', data: draft });
export const deleteDraft = (id: string, revision: number) =>
	request<boolean>({ url: `${root}/drafts/${id}`, method: 'delete', params: { revision } });
export const urgeInstance = (id: string) => request<number>({ url: `${root}/instances/${id}/urge`, method: 'post' });
