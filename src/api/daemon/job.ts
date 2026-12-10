import request from '/@/utils/request';
import type { Job, JobHandler, JobLog, JobPage, JobRequest } from '/@/types/job';

const root = '/admin/job-manager';
const servicePath = (service: string) => `${root}/services/${encodeURIComponent(service)}`;

export const listJobServices = () => request<unknown, { data: string[] }>({ url: `${root}/services` });
export const listJobHandlers = (service: string) => request<unknown, { data: JobHandler[] }>({ url: `${servicePath(service)}/handlers` });
export const listJobs = (service: string, params: { name?: string; enabled?: boolean; current: number; size: number }) =>
	request<unknown, { data: JobPage<Job> }>({ url: `${servicePath(service)}/tasks`, params });
export const saveJob = (service: string, data: JobRequest, id?: string) =>
	request({ url: `${servicePath(service)}/tasks${id ? `/${encodeURIComponent(id)}` : ''}`, method: id ? 'put' : 'post', data });
export const deleteJob = (service: string, id: string) =>
	request({ url: `${servicePath(service)}/tasks/${encodeURIComponent(id)}`, method: 'delete' });
export const operateJob = (service: string, id: string, action: 'enable' | 'pause' | 'run') =>
	request({ url: `${servicePath(service)}/tasks/${encodeURIComponent(id)}/${action}`, method: 'post' });
export const listJobLogs = (service: string, params: { jobId?: string; name?: string; status?: string; current: number; size: number }) =>
	request<unknown, { data: JobPage<JobLog> }>({ url: `${servicePath(service)}/logs`, params });
export const deleteJobLog = (service: string, id: string) =>
	request({ url: `${servicePath(service)}/logs/${encodeURIComponent(id)}`, method: 'delete' });
