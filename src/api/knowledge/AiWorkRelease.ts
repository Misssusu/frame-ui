import type { AI_WORK_PLATFORM, AI_WORK_PACKAGE_TYPE, AI_WORK_RELEASE_STATUS } from './ai-work-release.constants';
import type { AiWorkInstaller } from '/@/types/knowledge/ai-work-installer';
import { baseURL } from '/@/utils/globalProperties';
import other from '/@/utils/other';
import request from '/@/utils/request';

export interface AiWorkRelease {
	id: string;
	version: string;
	platform: (typeof AI_WORK_PLATFORM)[keyof typeof AI_WORK_PLATFORM];
	/** 1 增量（zip 更新包） 2 全量（安装包） */
	packageType: (typeof AI_WORK_PACKAGE_TYPE)[keyof typeof AI_WORK_PACKAGE_TYPE];
	fileCount: number;
	totalSize: number;
	releaseNotes?: string | null;
	/** 0 草稿 1 已发布 2 已撤回 */
	status: (typeof AI_WORK_RELEASE_STATUS)[keyof typeof AI_WORK_RELEASE_STATUS];
	publishTime?: string | null;
	createBy?: string;
	createTime?: string;
}

const base = '/knowledge/ai-work-release';

export const fetchAiWorkReleasePage = (params: Record<string, unknown>) => request({ url: `${base}/page`, method: 'get', params });

/** 原始字节流上传：关闭报文加密，否则请求体会被包成 {encryption}；不带查询参数，避免后端解密过滤器把文件读进内存。 */
export const uploadAiWorkRelease = (file: File, onProgress: (percent: number) => void) =>
	request({
		url: `${base}/upload/${encodeURIComponent(file.name)}`,
		method: 'put',
		data: file,
		timeout: 30 * 60 * 1000,
		headers: { 'Content-Type': 'application/octet-stream', 'Enc-Flag': 'false' },
		onUploadProgress: (event) => {
			if (event.total) onProgress(Math.round((event.loaded / event.total) * 100));
		},
	});

export const updateAiWorkRelease = (data: Pick<AiWorkRelease, 'id' | 'releaseNotes'>) => request({ url: base, method: 'put', data });

export const publishAiWorkRelease = (id: string) => request({ url: `${base}/${id}/publish`, method: 'put' });

export const revokeAiWorkRelease = (id: string) => request({ url: `${base}/${id}/revoke`, method: 'put' });

export const deleteAiWorkRelease = (id: string) => request({ url: `${base}/${id}`, method: 'delete' });

export const getAiWorkInstaller = (platform: string, arch: string) =>
	request<unknown, { data: AiWorkInstaller | null }>({
		url: `${base}/installer/${encodeURIComponent(platform)}/${encodeURIComponent(arch)}`,
		method: 'get',
	});

export const aiWorkInstallerUrl = (platform: string, arch: string) =>
	new URL(
		`${(baseURL || '').replace(/\/$/, '')}${other.adaptationUrl(`${base}/download/${encodeURIComponent(platform)}/${encodeURIComponent(arch)}`)}`,
		window.location.origin
	).href;
