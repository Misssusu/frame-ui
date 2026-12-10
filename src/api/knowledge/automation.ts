import request from '/@/utils/request';

const base = '/knowledge/automation';
export interface TaskForm {
	id?: string;
	name: string;
	prompt: string;
	cron: string;
	skillIds: string[];
}
export interface TaskRow extends TaskForm {
	id: string;
	executor: string;
	enabled: boolean;
	nextExecution?: number;
}
export interface HistoryRow {
	id: string;
	name: string;
	executor: string;
	status: string;
	planned: number;
	started?: number;
	finished?: number;
	trigger_type: string;
	model?: string;
}
export interface RunDetail extends HistoryRow {
	prompt: string;
	skills: string;
	result?: string;
	files: { id: string; name: string }[];
}
export type AutomationRow = TaskRow | HistoryRow;
export const getPage = (history: boolean, params: Record<string, unknown>) =>
	request<never, { data: { records: AutomationRow[]; total: number } }>({ url: base + (history ? '/history' : '/page'), params });
export const getSkills = () => request<never, { data: { id: string; name: string }[] }>({ url: base + '/skills' });
export const saveTask = (form: TaskForm, enable: boolean) => request({ url: base, method: form.id ? 'put' : 'post', data: { ...form, enable } });
export const deleteTask = (id: string) => request({ url: base + '/' + id, method: 'delete' });
export const toggleTask = (id: string, enabled: boolean) =>
	request<never, { data: number }>({ url: base + '/' + id + '/enabled', method: 'post', params: { enabled } });
export const triggerRun = (id: string, retry: boolean) =>
	request({ url: base + (retry ? '/history/' + id + '/rerun' : '/' + id + '/run'), method: 'post' });
export const cancelRun = (id: string) => request({ url: base + '/history/' + id + '/cancel', method: 'post' });
export const getRun = (id: string) => request<never, { data: RunDetail }>({ url: base + '/history/' + id });
export const downloadFile = (run: string, id: string) =>
	request<never, Blob>({ url: base + '/history/' + run + '/files/' + id, responseType: 'blob' });
