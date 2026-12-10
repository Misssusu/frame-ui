import { i18n } from '/@/i18n';
import { ElMessage } from 'element-plus';
import type { FileInfo, SearchParams } from '/@/api/knowledge/storage';
import type { GroupInfo } from '/@/api/knowledge/storageGroup';
import { fetchFileList, searchFiles, searchByImage } from '/@/api/knowledge/storage';
import { fetchGroupList, getGroupStats } from '/@/api/knowledge/storageGroup';

/**
 * 判断是否为演示环境
 */
const isPreview = () => import.meta.env.VITE_PREVIEW_MODEL === 'true';

/**
 * Mock 文件数据 - 用于演示环境
 */
export const mockFileList: FileInfo[] = [
	{
		fileId: '1',
		fileName: 'pexels-pixabay-33101.jpg',
		fileType: 'image',
		fileSize: 2456789,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-33101.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-33101.jpg',
		groupId: '3',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '一只山雀在飞翔，翅膀完全展开，悬停在干枯的浆果枝条旁，抓拍了鸟类飞行的精彩瞬间。',
		aiAnalyzed: true,
		viewCount: 156,
		createTime: '2025-10-10 14:23:00',
		updateTime: '2025-10-10 14:23:00',
	},
	{
		fileId: '2',
		fileName: 'pexels-itfeelslikefilm-590471.jpg',
		fileType: 'image',
		fileSize: 3128456,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-itfeelslikefilm-590471.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-itfeelslikefilm-590471.jpg',
		groupId: '2',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '一个可爱的小孩戴着灰色针织帽，穿着绿色外套，在秋日的户外自然环境中，画面温馨自然。',
		aiAnalyzed: true,
		viewCount: 234,
		createTime: '2025-10-09 10:15:30',
		updateTime: '2025-10-09 10:15:30',
	},
	{
		fileId: '3',
		fileName: 'pexels-bkrustev-225203.jpg',
		fileType: 'image',
		fileSize: 4567890,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-bkrustev-225203.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-bkrustev-225203.jpg',
		groupId: '1',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '壮美的山水风光，蜿蜒的湖泊环绕青山，前景盛开着紫色的花朵，湖光山色交相辉映。',
		aiAnalyzed: true,
		viewCount: 89,
		createTime: '2025-10-08 16:42:18',
		updateTime: '2025-10-08 16:42:18',
	},
	{
		fileId: '4',
		fileName: 'pexels-pixabay-432786.jpg',
		fileType: 'image',
		fileSize: 2987654,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-432786.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-432786.jpg',
		groupId: '1',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '精美的微距摄影，晶莹剔透的水珠悬挂在绿色叶片上，背景虚化呈现出梦幻的绿色光影。',
		aiAnalyzed: true,
		viewCount: 312,
		createTime: '2025-10-07 09:30:45',
		updateTime: '2025-10-07 09:30:45',
	},
	{
		fileId: '5',
		fileName: 'pexels-pixabay-53957.jpg',
		fileType: 'image',
		fileSize: 3456789,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-53957.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-53957.jpg',
		groupId: '3',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '一只棕色蝴蝶停留在橙红色的花朵上，翅膀上的白色斑点清晰可见，微距拍摄展现细节之美。',
		aiAnalyzed: true,
		viewCount: 178,
		createTime: '2025-10-06 13:22:11',
		updateTime: '2025-10-06 13:22:11',
	},
	{
		fileId: '6',
		fileName: 'pexels-pixabay-36744.jpg',
		fileType: 'image',
		fileSize: 2134567,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-36744.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-36744.jpg',
		groupId: '1',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '壮观的日落景象，太阳低悬在地平线上，天空呈现出橙红色的晚霞，前景树木形成美丽的剪影。',
		aiAnalyzed: true,
		viewCount: 267,
		createTime: '2025-10-05 11:08:33',
		updateTime: '2025-10-05 11:08:33',
	},
	{
		fileId: '7',
		fileName: 'pexels-pixabay-460775.jpg',
		fileType: 'image',
		fileSize: 3789012,
		fileUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-460775.jpg',
		thumbnailUrl: 'https://minio.frame.vip/oss/202510/pexels-pixabay-460775.jpg',
		groupId: '3',
		userId: '1',
		width: 1920,
		height: 1280,
		aiContent: '一只可爱的松鼠站立在花盆边缘，蓬松的尾巴高高翘起，周围盛开着鲜艳的红色花朵，生动有趣。',
		aiAnalyzed: true,
		viewCount: 145,
		createTime: '2025-10-04 15:55:20',
		updateTime: '2025-10-04 15:55:20',
	},
];

/**
 * Mock 分组数据 - 用于演示环境
 */
export const mockGroupList: GroupInfo[] = [
	{
		id: '1',
		groupName: '风景摄影',
		parentId: undefined,
		description: '自然风光、山川湖泊等风景类图片',
		userId: '1',
		isSystem: false,
		createTime: '2025-10-01 10:00:00',
		updateTime: '2025-10-01 10:00:00',
	},
	{
		id: '2',
		groupName: '人物肖像',
		parentId: undefined,
		description: '人物摄影、肖像特写等',
		userId: '1',
		isSystem: false,
		createTime: '2025-10-01 10:00:00',
		updateTime: '2025-10-01 10:00:00',
	},
	{
		id: '3',
		groupName: '动物摄影',
		parentId: undefined,
		description: '野生动物、宠物等动物类图片',
		userId: '1',
		isSystem: false,
		createTime: '2025-10-01 10:00:00',
		updateTime: '2025-10-01 10:00:00',
	},
];

/**
 * Mock 统计数据 - 用于演示环境
 */
export const mockStats = {
	total: 7,
};

/**
 * 加载分组列表（包装函数）
 */
export const loadGroupsWrapper = async (): Promise<GroupInfo[]> => {
	if (isPreview()) {
		return mockGroupList;
	}

	try {
		const { data } = await fetchGroupList();
		return data || [];
	} catch {
		return [];
	}
};

/**
 * 加载统计信息（包装函数）
 */
export const loadStatsWrapper = async (): Promise<{ total: number }> => {
	if (isPreview()) {
		return mockStats;
	}

	try {
		const { data } = await getGroupStats();
		return data || { total: 0 };
	} catch {
		return { total: 0 };
	}
};

/**
 * 加载文件列表（包装函数）
 */
export const loadFilesWrapper = async (
	groupId?: number | string,
	currentPage: number = 1,
	pageSize: number = 12
): Promise<{ records: FileInfo[]; total: number }> => {
	if (isPreview()) {
		let filteredFiles = [...mockFileList];

		if (groupId === 'recent') {
			// 最近上传：取前6条
			filteredFiles = filteredFiles.slice(0, 6);
		} else if (groupId !== undefined) {
			// 按分组过滤
			filteredFiles = filteredFiles.filter((file) => file.groupId === groupId);
		}

		return {
			records: filteredFiles,
			total: filteredFiles.length,
		};
	}

	const params: SearchParams = {
		current: currentPage,
		size: pageSize,
	};

	if (groupId === 'recent') {
		params.current = 1;
		params.size = 6;
		params.descs = ['create_time'];
	} else if (groupId !== undefined) {
		params.groupId = groupId as number;
	}

	const { data } = await fetchFileList(params);
	return {
		records: data.records || [],
		total: Number(data?.total) || 0,
	};
};

/**
 * 文本搜索（包装函数）
 */
export const searchFilesWrapper = async (
	searchParams: { keyword: string; fileType: string; sortBy: string },
	currentPage: number = 1,
	pageSize: number = 12
): Promise<{ records: FileInfo[]; total: number }> => {
	if (isPreview()) {
		let filteredFiles = mockFileList.filter((file) => {
			const keyword = searchParams.keyword.toLowerCase();
			return file.fileName.toLowerCase().includes(keyword) || file.aiContent?.toLowerCase().includes(keyword);
		});

		// 文件类型过滤
		if (searchParams.fileType) {
			filteredFiles = filteredFiles.filter((file) => file.fileType === searchParams.fileType);
		}

		return {
			records: filteredFiles,
			total: filteredFiles.length,
		};
	}

	const params: SearchParams = {
		keyword: searchParams.keyword,
		current: currentPage,
		size: pageSize,
		fileType: searchParams.fileType || undefined,
	};

	if (searchParams.sortBy) {
		params.descs = [searchParams.sortBy];
	}

	const { data } = await searchFiles(params);
	return {
		records: data.records || data || [],
		total: Number(data?.total) || (Array.isArray(data) ? data.length : 0),
	};
};

/**
 * 以图搜图（包装函数）
 */
export const searchByImageWrapper = async (
	file: File,
	currentPage: number = 1,
	pageSize: number = 12
): Promise<{ records: FileInfo[]; total: number }> => {
	if (isPreview()) {
		// 随机返回 3-5 张图片
		const count = Math.floor(Math.random() * 3) + 3;
		const shuffled = [...mockFileList].sort(() => 0.5 - Math.random());
		const records = shuffled.slice(0, count);

		return {
			records,
			total: records.length,
		};
	}

	const formData = new FormData();
	formData.append('imageFile', file);

	const { data } = await searchByImage(formData, {
		current: currentPage,
		size: pageSize,
	});

	return {
		records: data.records || data || [],
		total: Number(data?.total) || (Array.isArray(data) ? data.length : 0),
	};
};

/**
 * 检查是否可以执行修改操作（包装函数）
 * @returns true 表示可以执行，false 表示是演示环境不可执行
 */
export const checkModifyPermission = (operationName: string = i18n.global.t('knowledgeAiStorage.operation')): boolean => {
	if (isPreview()) {
		ElMessage.warning(i18n.global.t('knowledgeAiStorage.previewUnsupported', { operation: operationName }));
		return false;
	}
	return true;
};

/**
 * 获取图片 URL（根据环境返回正确的 URL）
 */
export const getImageUrl = (fileUrl: string, baseURL: string = ''): string => {
	if (isPreview()) {
		return fileUrl; // 演示环境使用完整 URL
	}
	return baseURL + fileUrl; // 生产环境拼接 baseURL
};
