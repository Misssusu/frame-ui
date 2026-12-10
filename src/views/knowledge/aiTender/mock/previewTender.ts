import type {
	AiTenderItem,
	AiTenderProjectCreate,
	AiTenderReference,
	AiTenderRunType,
	AiTenderSection,
	AiTenderWorkspace,
} from '/@/types/aiTender';
import { generateUUID } from '/@/utils/other';

export const PREVIEW_TENDER_PROJECT_NAME = '政务服务中心国产化办公终端设备采购项目';
export const PREVIEW_TENDER_MODEL = 'DeepSeek-V3（演示）';

export const PREVIEW_TENDER_MARKDOWN = `# 政务服务中心国产化办公终端设备采购项目招标文件

## 一、项目概况

- 采购人：某市政务服务中心
- 项目类型：货物类
- 采购内容：国产化办公终端、配套操作系统、办公软件及部署服务
- 交付期限：合同签订后 30 个自然日内完成供货、安装、调试和验收
- 质保期限：整机不少于 3 年，提供原厂上门服务

## 二、采购范围

1. 国产化台式办公终端 200 套。
2. 国产化笔记本电脑 50 套。
3. 配套操作系统、流式办公软件、版式办公软件和安全软件授权。
4. 设备部署、数据迁移、人员培训及三年运维服务。

## 三、主要技术参数

### 3.1 台式办公终端

- 处理器应采用国产 CPU，物理核心数不少于 8 核。
- 内存容量不少于 16 GB，支持扩展至 32 GB。
- 固态硬盘容量不少于 512 GB。
- 显示器尺寸不小于 23.8 英寸，分辨率不低于 1920×1080。
- 应兼容采购人现有打印机、扫描仪及身份认证设备。

### 3.2 笔记本电脑

- 处理器应采用国产 CPU，物理核心数不少于 8 核。
- 内存容量不少于 16 GB，固态硬盘容量不少于 512 GB。
- 屏幕尺寸不小于 14 英寸，整机重量不高于 1.8 kg。
- 电池连续办公续航时间不少于 8 小时。

### 3.3 软件与适配

- 操作系统、办公软件和安全软件须提供合法授权。
- 投标人须完成现有业务系统、外设和常用文档格式的兼容性验证。
- 对发现的兼容问题提供书面解决方案、责任人和完成时限。

## 四、商务与服务要求

- 投标人应提供详细供货计划、实施方案和项目组织架构。
- 项目经理须具有同类项目实施经验，并在项目期间保持稳定。
- 接到故障通知后 30 分钟内响应，2 小时内给出处置方案。
- 每季度至少开展一次巡检并提交巡检报告。
- 为采购人提供不少于 2 场管理员培训和 4 场用户培训。

## 五、资格条件

1. 具有独立承担民事责任的能力。
2. 具有良好的商业信誉和健全的财务会计制度。
3. 具有履行合同所必需的设备和专业技术能力。
4. 参加政府采购活动前三年内，在经营活动中没有重大违法记录。
5. 本项目不接受联合体投标。

## 六、评分标准

### 6.1 报价得分（30 分）

满足招标文件要求且投标价格最低的有效投标报价为评标基准价，价格得分按照评标办法计算。

### 6.2 技术响应（35 分）

- 核心技术参数全部满足得 20 分，每出现一项负偏离扣 3 分。
- 兼容适配方案完整、验证路径清晰得 8 分。
- 产品稳定性、安全性和可维护性方案优秀得 7 分。

### 6.3 实施与服务（25 分）

- 项目实施计划完整、里程碑清晰得 10 分。
- 运维服务体系、响应机制和备件保障完善得 10 分。
- 培训方案具有针对性和可执行性得 5 分。

### 6.4 类似业绩（10 分）

近三年每提供一个同类国产化终端项目业绩得 2 分，最高 10 分，须提供合同关键页和验收材料。

## 七、废标条款

出现下列任一情形，投标将被否决：

1. 未按要求签字或加盖公章。
2. 未提供法定代表人身份证明或有效授权委托书。
3. 投标有效期短于招标文件规定期限。
4. 核心技术参数存在负偏离。
5. 报价超过采购预算或最高限价。
6. 未实质性响应交付期限、质保期限或付款条件。
7. 提供虚假材料，或不同投标文件存在异常一致情形。

## 八、投标文件编制要求

投标文件应至少包括投标函、资格证明、报价明细、技术响应表、商务响应表、实施方案、售后服务方案、培训方案、类似业绩和其他必要附件。投标人应逐条响应技术参数、评分标准和废标条款，并标注证明材料所在页码。
`;

export function createPreviewTenderFile(): File {
	return new File([PREVIEW_TENDER_MARKDOWN], `${PREVIEW_TENDER_PROJECT_NAME}-招标文件.md`, {
		type: 'text/markdown;charset=utf-8',
		lastModified: Date.now(),
	});
}

export function createPreviewTenderWorkspace(input: AiTenderProjectCreate, projectId = createPreviewTenderId()): AiTenderWorkspace {
	const now = formatDateTime(new Date());
	const references = createReferences(projectId, input.datasetIds ?? [], input.referenceFiles ?? []);
	return {
		project: {
			id: projectId,
			projectName: input.projectName,
			projectType: input.projectType,
			status: 'UPLOADED',
			modelName: input.modelName ?? PREVIEW_TENDER_MODEL,
			autoIllustration: Boolean(input.autoIllustration),
			interpretationContent: null,
			errorMessage: null,
			sourceVersion: 1,
			requirementsVersion: 0,
			outlineVersion: 0,
			documentVersion: 0,
			projectVersion: 1,
			createTime: now,
			updateTime: now,
		},
		source: {
			id: `${projectId}-source`,
			projectId,
			sourceType: 'UPLOAD',
			fileName: input.file.name,
			fileExtension: input.file.name.split('.').pop()?.toLowerCase() ?? null,
			contentType: input.file.type || 'text/markdown',
			fileSize: input.file.size,
			parsedContent: PREVIEW_TENDER_MARKDOWN,
			contentLength: PREVIEW_TENDER_MARKDOWN.length,
			createTime: now,
		},
		items: [],
		sections: [],
		latestRun: null,
		references,
		visuals: [],
		referenceWarning: null,
	};
}

export function createPreviewSeedWorkspaces(): AiTenderWorkspace[] {
	const checked = createPreviewTenderWorkspace(
		{
			file: createPreviewTenderFile(),
			projectName: PREVIEW_TENDER_PROJECT_NAME,
			projectType: 'GOODS',
			modelName: PREVIEW_TENDER_MODEL,
			autoIllustration: false,
			datasetIds: ['preview-dataset-product', 'preview-dataset-service'],
		},
		'preview-tender-complete'
	);
	applyPreviewTenderRun(checked, 'INTERPRET');
	applyPreviewTenderRun(checked, 'EXTRACT');
	applyPreviewTenderRun(checked, 'OUTLINE');
	applyPreviewTenderRun(checked, 'WRITE_ALL');
	applyPreviewTenderRun(checked, 'CHECK');
	checked.project.createTime = '2026-07-28 09:30:00';
	checked.project.updateTime = '2026-07-28 10:08:00';

	const outlineReady = createPreviewTenderWorkspace(
		{
			file: createPreviewTenderFile(),
			projectName: '智慧园区运维服务采购项目（演示）',
			projectType: 'SERVICE',
			modelName: PREVIEW_TENDER_MODEL,
			autoIllustration: false,
		},
		'preview-tender-outline'
	);
	applyPreviewTenderRun(outlineReady, 'INTERPRET');
	applyPreviewTenderRun(outlineReady, 'EXTRACT');
	applyPreviewTenderRun(outlineReady, 'OUTLINE');
	outlineReady.project.createTime = '2026-07-27 15:20:00';
	outlineReady.project.updateTime = '2026-07-27 15:46:00';

	return [checked, outlineReady];
}

export function applyPreviewTenderRun(workspace: AiTenderWorkspace, runType: AiTenderRunType, sectionId?: string): void {
	const now = formatDateTime(new Date());
	if (runType === 'INTERPRET') {
		workspace.project.interpretationContent = JSON.stringify({
			projectOverview: '采购国产化台式终端 200 套、笔记本 50 套，以及配套软件授权、部署迁移、培训和三年运维服务。',
			keyDates: ['合同签订后 30 个自然日内完成交付、安装、调试和验收', '整机质保不少于 3 年'],
			qualifications: ['具备独立承担民事责任能力', '具有履约所需设备和专业能力', '近三年无重大违法记录', '不接受联合体投标'],
			deliveryScope: ['终端与软件供货', '业务系统和外设兼容适配', '数据迁移与培训', '三年运维和季度巡检'],
			responseStrategy: ['用逐项偏离表证明核心参数无负偏离', '围绕技术、实施、服务和业绩四类评分项组织证据', '签章、授权和报价材料设置双人复核'],
		});
		workspace.project.status = 'INTERPRETED';
		clearAfter(workspace, 'INTERPRET');
	}
	if (runType === 'EXTRACT') {
		workspace.items = createResponseItems(workspace.project.id, workspace.source?.id ?? null);
		workspace.project.requirementsVersion += 1;
		workspace.project.status = 'REQUIREMENTS_READY';
		clearAfter(workspace, 'REQUIREMENTS');
	}
	if (runType === 'OUTLINE') {
		workspace.sections = createOutline(workspace.project.id, workspace.items);
		workspace.project.outlineVersion += 1;
		workspace.project.status = 'OUTLINE_READY';
		workspace.project.documentVersion = 0;
		workspace.items = workspace.items.filter((item) => item.itemType !== 'RISK');
		workspace.visuals = [];
	}
	if (runType === 'WRITE_SECTION' && sectionId) {
		workspace.sections = workspace.sections.map((section) =>
			section.id === sectionId && isLeafSection(section, workspace.sections)
				? {
						...section,
						contentMd: createSectionContent(section),
						writeStatus: 'COMPLETED',
						contentVersion: section.contentVersion + 1,
				  }
				: section
		);
		workspace.project.documentVersion += 1;
		workspace.project.status = 'DRAFT_READY';
		workspace.items = workspace.items.filter((item) => item.itemType !== 'RISK');
	}
	if (runType === 'WRITE_ALL') {
		workspace.sections = workspace.sections.map((section) =>
			isLeafSection(section, workspace.sections)
				? {
						...section,
						contentMd: section.contentMd?.trim() || createSectionContent(section),
						writeStatus: 'COMPLETED',
						contentVersion: Math.max(1, section.contentVersion + (section.contentMd?.trim() ? 0 : 1)),
				  }
				: section
		);
		workspace.project.documentVersion += 1;
		workspace.project.status = 'DRAFT_READY';
		workspace.items = workspace.items.filter((item) => item.itemType !== 'RISK');
	}
	if (runType === 'CHECK') {
		workspace.items = [...workspace.items.filter((item) => item.itemType !== 'RISK'), ...createRiskItems(workspace.project.id, workspace.source?.id ?? null)];
		workspace.project.status = 'CHECKED';
	}
	workspace.project.projectVersion += 1;
	workspace.project.updateTime = now;
}

export function createPreviewTenderId(): string {
	return `preview-tender-${Date.now()}-${generateUUID().slice(0, 8)}`;
}

function createResponseItems(projectId: string, sourceId: string | null): AiTenderItem[] {
	const items: Array<Omit<AiTenderItem, 'id' | 'projectId' | 'sourceId' | 'sortOrder'>> = [
		{
			itemType: 'REQUIREMENT',
			itemCode: 'REQ-001',
			title: '国产化台式终端技术响应',
			content: '台式终端不少于 8 核国产 CPU、16 GB 内存和 512 GB 固态硬盘，显示器不小于 23.8 英寸。',
			mandatory: true,
			severity: 'HIGH',
			sourceLocator: '第三章 3.1 台式办公终端',
			evidenceText: '处理器应采用国产 CPU，物理核心数不少于 8 核。',
		},
		{
			itemType: 'REQUIREMENT',
			itemCode: 'REQ-002',
			title: '笔记本续航与重量',
			content: '笔记本重量不高于 1.8 kg，连续办公续航不少于 8 小时。',
			mandatory: true,
			severity: 'HIGH',
			sourceLocator: '第三章 3.2 笔记本电脑',
			evidenceText: '整机重量不高于 1.8 kg，电池连续办公续航时间不少于 8 小时。',
		},
		{
			itemType: 'REQUIREMENT',
			itemCode: 'REQ-003',
			title: '交付与验收期限',
			content: '合同签订后 30 个自然日内完成供货、安装、调试和验收。',
			mandatory: true,
			severity: 'CRITICAL',
			sourceLocator: '第一章 项目概况',
			evidenceText: '交付期限：合同签订后 30 个自然日内完成供货、安装、调试和验收。',
		},
		{
			itemType: 'REQUIREMENT',
			itemCode: 'REQ-004',
			title: '故障响应与运维',
			content: '30 分钟内响应、2 小时内给出处置方案，每季度至少一次巡检。',
			mandatory: true,
			severity: 'MEDIUM',
			sourceLocator: '第四章 商务与服务要求',
			evidenceText: '接到故障通知后 30 分钟内响应，2 小时内给出处置方案。',
		},
		{
			itemType: 'SCORE',
			itemCode: 'SCORE-001',
			title: '技术响应',
			content: '核心参数、兼容适配、稳定性、安全性及可维护性。',
			mandatory: false,
			maxScore: 35,
			severity: null,
			sourceLocator: '第六章 6.2 技术响应',
			evidenceText: '核心技术参数全部满足得 20 分。',
		},
		{
			itemType: 'SCORE',
			itemCode: 'SCORE-002',
			title: '实施与服务',
			content: '项目计划、里程碑、运维机制、备件和培训方案。',
			mandatory: false,
			maxScore: 25,
			severity: null,
			sourceLocator: '第六章 6.3 实施与服务',
			evidenceText: '项目实施计划完整、里程碑清晰得 10 分。',
		},
		{
			itemType: 'SCORE',
			itemCode: 'SCORE-003',
			title: '类似业绩',
			content: '近三年同类国产化终端项目业绩，需提供合同关键页和验收材料。',
			mandatory: false,
			maxScore: 10,
			severity: null,
			sourceLocator: '第六章 6.4 类似业绩',
			evidenceText: '每提供一个同类项目业绩得 2 分，最高 10 分。',
		},
		{
			itemType: 'DISQUALIFICATION',
			itemCode: 'DQ-001',
			title: '签字盖章不完整',
			content: '未按要求签字或加盖公章将被否决。',
			mandatory: true,
			severity: 'CRITICAL',
			sourceLocator: '第七章 废标条款第 1 项',
			evidenceText: '未按要求签字或加盖公章。',
		},
		{
			itemType: 'DISQUALIFICATION',
			itemCode: 'DQ-002',
			title: '核心参数负偏离',
			content: '任一核心技术参数负偏离将导致无效投标。',
			mandatory: true,
			severity: 'CRITICAL',
			sourceLocator: '第七章 废标条款第 4 项',
			evidenceText: '核心技术参数存在负偏离。',
		},
		{
			itemType: 'DISQUALIFICATION',
			itemCode: 'DQ-003',
			title: '报价超过最高限价',
			content: '报价不得超过采购预算或最高限价。',
			mandatory: true,
			severity: 'CRITICAL',
			sourceLocator: '第七章 废标条款第 5 项',
			evidenceText: '报价超过采购预算或最高限价。',
		},
	];
	return items.map((item, index) => ({
		...item,
		id: `${projectId}-item-${index + 1}`,
		projectId,
		sourceId,
		sortOrder: index,
	}));
}

function createOutline(projectId: string, items: AiTenderItem[]): AiTenderSection[] {
	const itemId = (code: string) => items.find((item) => item.itemCode === code)?.id ?? null;
	const nodes: Array<Omit<AiTenderSection, 'projectId' | 'contentVersion' | 'writeStatus'>> = [
		{ id: `${projectId}-s1`, parentId: null, sectionNo: '1', title: '资格及商务响应', level: 1, sortOrder: 0 },
		{ id: `${projectId}-s1-1`, parentId: `${projectId}-s1`, sectionNo: '1.1', title: '资格证明材料', level: 2, sortOrder: 0 },
		{ id: `${projectId}-s1-1-1`, parentId: `${projectId}-s1-1`, sourceItemId: itemId('DQ-001'), sectionNo: '1.1.1', title: '投标函与授权文件', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s1-2`, parentId: `${projectId}-s1`, sectionNo: '1.2', title: '商务条款响应', level: 2, sortOrder: 1 },
		{ id: `${projectId}-s1-2-1`, parentId: `${projectId}-s1-2`, sourceItemId: itemId('REQ-003'), sectionNo: '1.2.1', title: '交付、验收与质保承诺', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s2`, parentId: null, sectionNo: '2', title: '技术响应方案', level: 1, sortOrder: 1 },
		{ id: `${projectId}-s2-1`, parentId: `${projectId}-s2`, sectionNo: '2.1', title: '产品技术响应', level: 2, sortOrder: 0 },
		{ id: `${projectId}-s2-1-1`, parentId: `${projectId}-s2-1`, sourceItemId: itemId('REQ-001'), sectionNo: '2.1.1', title: '台式终端参数与偏离表', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s2-1-2`, parentId: `${projectId}-s2-1`, sourceItemId: itemId('REQ-002'), sectionNo: '2.1.2', title: '笔记本参数与检测证明', level: 3, sortOrder: 1 },
		{ id: `${projectId}-s2-2`, parentId: `${projectId}-s2`, sectionNo: '2.2', title: '兼容适配方案', level: 2, sortOrder: 1 },
		{ id: `${projectId}-s2-2-1`, parentId: `${projectId}-s2-2`, sourceItemId: itemId('SCORE-001'), sectionNo: '2.2.1', title: '软硬件兼容验证路径', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s3`, parentId: null, sectionNo: '3', title: '实施与服务方案', level: 1, sortOrder: 2 },
		{ id: `${projectId}-s3-1`, parentId: `${projectId}-s3`, sectionNo: '3.1', title: '项目实施组织', level: 2, sortOrder: 0 },
		{ id: `${projectId}-s3-1-1`, parentId: `${projectId}-s3-1`, sourceItemId: itemId('SCORE-002'), sectionNo: '3.1.1', title: '供货部署与里程碑计划', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s3-2`, parentId: `${projectId}-s3`, sectionNo: '3.2', title: '运维与培训', level: 2, sortOrder: 1 },
		{ id: `${projectId}-s3-2-1`, parentId: `${projectId}-s3-2`, sourceItemId: itemId('REQ-004'), sectionNo: '3.2.1', title: '服务响应、巡检与培训', level: 3, sortOrder: 0 },
		{ id: `${projectId}-s4`, parentId: null, sectionNo: '4', title: '项目业绩与证明材料', level: 1, sortOrder: 3 },
		{ id: `${projectId}-s4-1`, parentId: `${projectId}-s4`, sectionNo: '4.1', title: '同类项目案例', level: 2, sortOrder: 0 },
		{ id: `${projectId}-s4-1-1`, parentId: `${projectId}-s4-1`, sourceItemId: itemId('SCORE-003'), sectionNo: '4.1.1', title: '业绩清单与验收证明', level: 3, sortOrder: 0 },
	];
	return nodes.map((node) => ({
		...node,
		projectId,
		sourceItemId: node.sourceItemId ?? null,
		sectionType: node.level === 3 ? 'CONTENT' : 'GROUP',
		planJson: node.level === 3 ? JSON.stringify({ objective: `完整响应“${node.title}”`, keyPoints: ['逐条回应要求', '给出证据定位', '明确责任与承诺'] }) : null,
		contentMd: null,
		writeStatus: 'PENDING',
		contentVersion: 0,
	}));
}

function createSectionContent(section: AiTenderSection): string {
	return `# ${section.sectionNo ?? ''} ${section.title}

## 响应结论

我方已充分理解本章节对应的招标要求，并作出无偏离响应。所有参数、期限和服务承诺均以投标文件所附证明材料为准。

## 实施说明

- 按照“需求确认—方案评审—供货部署—联调验证—培训验收”的路径组织实施。
- 为关键任务明确责任人、交付物、完成时限和验收标准，形成可追踪的闭环台账。
- 对核心参数、授权材料和服务承诺执行编制人、复核人双重校验。

## 证明材料

本节对应的产品证明、实施计划、人员材料及承诺函将在正式投标文件中按目录顺序附后，并标注准确页码，便于评审人员核验。`;
}

function createRiskItems(projectId: string, sourceId: string | null): AiTenderItem[] {
	return [
		{
			id: `${projectId}-risk-1`,
			projectId,
			sourceId,
			itemType: 'RISK',
			itemCode: 'RISK-001',
			title: '签章页仍需人工确认',
			content: '正文已生成，但签字盖章属于线下材料，系统无法确认是否齐全。',
			mandatory: true,
			severity: 'CRITICAL',
			sourceLocator: '第七章 废标条款第 1 项 / 资格及商务响应',
			evidenceText: '未按要求签字或加盖公章，投标将被否决。',
			reason: '演示正文中仅保留了签章位置说明，尚无已签章扫描件。',
			suggestion: '导出正式文件后，由项目负责人逐页核对签字盖章位置并留存复核记录。',
			sortOrder: 0,
		},
		{
			id: `${projectId}-risk-2`,
			projectId,
			sourceId,
			itemType: 'RISK',
			itemCode: 'RISK-002',
			title: '核心参数证明材料待补页码',
			content: '参数响应结论完整，但部分检测报告尚未填写最终附件页码。',
			mandatory: true,
			severity: 'HIGH',
			sourceLocator: '第三章 3.1、3.2 / 技术响应方案',
			evidenceText: '核心技术参数存在负偏离将导致无效投标。',
			reason: '生成正文使用的是演示资料，无法自动获知正式检测报告装订页码。',
			suggestion: '装订前补齐 CPU、内存、续航和兼容性证明材料页码，并逐项回查偏离表。',
			sortOrder: 1,
		},
		{
			id: `${projectId}-risk-3`,
			projectId,
			sourceId,
			itemType: 'RISK',
			itemCode: 'RISK-003',
			title: '报价与最高限价需复核',
			content: '当前演示流程未接入正式报价清单，无法判断总价是否超过最高限价。',
			mandatory: true,
			severity: 'MEDIUM',
			sourceLocator: '第七章 废标条款第 5 项',
			evidenceText: '报价超过采购预算或最高限价，投标将被否决。',
			reason: '报价属于正式填报数据，演示环境不保存真实商务信息。',
			suggestion: '提交前由商务负责人复算分项报价、税率与总价，并与最高限价交叉核验。',
			sortOrder: 2,
		},
	];
}

function createReferences(projectId: string, datasetIds: string[], files: File[]): AiTenderReference[] {
	const now = formatDateTime(new Date());
	return [
		...datasetIds.map((datasetId, index) => ({
			id: `${projectId}-dataset-${index + 1}`,
			projectId,
			referenceType: 'DATASET' as const,
			datasetId,
			datasetName: previewDatasetName(datasetId),
			status: 'READY' as const,
			createTime: now,
		})),
		...files.map((file, index) => ({
			id: `${projectId}-file-${index + 1}`,
			projectId,
			referenceType: 'FILE' as const,
			fileName: file.name,
			fileExtension: file.name.split('.').pop()?.toLowerCase() ?? null,
			fileSize: file.size,
			status: 'READY' as const,
			createTime: now,
		})),
	];
}

function previewDatasetName(datasetId: string): string {
	const names: Record<string, string> = {
		'preview-dataset-product': '国产化终端产品资料库',
		'preview-dataset-service': '项目实施与售后服务案例库',
		'preview-dataset-company': '企业资质与业绩材料库',
	};
	return names[datasetId] ?? `演示知识库 ${datasetId}`;
}

function clearAfter(workspace: AiTenderWorkspace, stage: 'INTERPRET' | 'REQUIREMENTS'): void {
	if (stage === 'INTERPRET') {
		workspace.items = [];
		workspace.project.requirementsVersion = 0;
	}
	workspace.sections = [];
	workspace.visuals = [];
	workspace.project.outlineVersion = 0;
	workspace.project.documentVersion = 0;
}

function isLeafSection(section: AiTenderSection, sections: readonly AiTenderSection[]): boolean {
	return !sections.some((child) => child.parentId === section.id);
}

function formatDateTime(value: Date): string {
	const pad = (number: number) => String(number).padStart(2, '0');
	return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())} ${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(
		value.getSeconds()
	)}`;
}
