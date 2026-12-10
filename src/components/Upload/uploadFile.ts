export const systemFileUploadUrl = '/admin/sys-file/upload';

export function getUploadValidationError(file: File, rules: { fileType: string[]; fileSize: number; minFileSize?: number }) {
	const extension = file.name.split('.').pop()!;
	if (rules.fileType.length && !rules.fileType.includes(extension)) {
		return { key: 'uploadValidation.invalidType', params: { types: rules.fileType.join('/') } };
	}
	if (rules.minFileSize && file.size < rules.minFileSize * 1024) {
		return { key: 'uploadValidation.minSize', params: { size: rules.minFileSize } };
	}
	if (rules.fileSize && file.size > rules.fileSize * 1024 * 1024) {
		return { key: 'uploadValidation.maxSize', params: { size: rules.fileSize } };
	}
}

export function uploadedFileItem(file: File, data: { url: string; fileName: string }) {
	return {
		name: file.name,
		url: `${data.url}&originalFileName=${file.name}`,
		fileUrl: data.fileName,
		fileSize: file.size,
		fileName: file.name,
		fileType: file.type,
	};
}
