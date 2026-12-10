/** PigWork 发布协议值，保持与后端 AiWork 枚举一致。 */
export const AI_WORK_PLATFORM = {
	WINDOWS: 'windows',
	MAC: 'mac',
	LINUX: 'linux',
} as const;

export const AI_WORK_ARCHITECTURE = {
	X64: 'x64',
	ARM64: 'arm64',
} as const;

export const AI_WORK_RELEASE_STATUS = {
	DRAFT: '0',
	PUBLISHED: '1',
	REVOKED: '2',
} as const;

export const AI_WORK_PACKAGE_TYPE = {
	BUNDLE: '1',
	INSTALLER: '2',
} as const;

// 顺序、大小写及校验规则与原上传入口一致。
export const AI_WORK_UPLOAD_EXTENSIONS = ['zip', 'exe', 'dmg', 'AppImage', 'deb'] as const;
export const AI_WORK_UPLOAD_ACCEPT = AI_WORK_UPLOAD_EXTENSIONS.map((extension) => `.${extension}`).join(',');
export const AI_WORK_UPLOAD_PATTERN = new RegExp(`\\.(${AI_WORK_UPLOAD_EXTENSIONS.join('|')})$`);
export const AI_WORK_MAX_UPLOAD_SIZE = 2 * 1024 * 1024 * 1024;
export const AI_WORK_MAX_NOTES_LENGTH = 2000;
