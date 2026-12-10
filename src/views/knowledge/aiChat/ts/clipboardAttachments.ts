import request, { CommonHeaderEnum } from '/@/utils/request';
import { systemFileUploadUrl, uploadedFileItem } from '/@/components/Upload/uploadFile';

export function getClipboardFiles(data: DataTransfer | null): File[] {
	if (!data) return [];
	if (data.files.length) return Array.from(data.files);
	return Array.from(data.items)
		.filter((item) => item.kind === 'file')
		.map((item) => item.getAsFile())
		.filter((file): file is File => file !== null);
}

export async function uploadClipboardFile(file: File, signal: AbortSignal) {
	const data = new FormData();
	data.append('dir', '');
	data.append('file', file);
	const result = await request.post(systemFileUploadUrl, data, {
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
		signal,
	});
	if (result.code !== 0 || !result.data?.url) throw new Error(result.msg);
	return uploadedFileItem(file, result.data);
}
