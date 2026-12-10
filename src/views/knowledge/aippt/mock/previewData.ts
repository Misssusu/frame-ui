import type {
	AipptGenerateFormValue,
	AipptOutline,
	AipptProject,
	AipptSlide,
	AipptTemplate,
	AipptVisualPlan,
} from '/@/types/aippt';
import { DEFAULT_END_TEXT } from '../core/planning';

export const PREVIEW_AIPPT_MODEL_NAME = 'DeepSeek:deepseek-v4-flash';

interface PreviewTemplateDefinition {
	id: string;
	name: string;
	code: string;
	primary: string;
	accent: string;
	background: string;
	description: string;
}

const PREVIEW_TEMPLATE_DEFINITIONS: PreviewTemplateDefinition[] = [
	{
		id: 'preview-template-business-blue',
		name: '商务蓝',
		code: 'frame-business-blue',
		primary: '#1769E0',
		accent: '#43B5A0',
		background: '#F4F8FF',
		description: '适合经营分析、产品方案和商务汇报',
	},
	{
		id: 'preview-template-government-red',
		name: '政务红',
		code: 'national-day-party-building',
		primary: '#B8322A',
		accent: '#D8A64A',
		background: '#FFF8F3',
		description: '适合政务工作、党建活动和专题汇报',
	},
	{
		id: 'preview-template-review-blue',
		name: '述职蓝',
		code: 'performance-review-blue',
		primary: '#2457A6',
		accent: '#55A7D9',
		background: '#F3F7FC',
		description: '适合年度述职、工作总结和目标规划',
	},
];

export const PREVIEW_AIPPT_TEMPLATES: AipptTemplate[] = PREVIEW_TEMPLATE_DEFINITIONS.map((definition, index) => ({
	id: definition.id,
	name: definition.name,
	code: definition.code,
	coverUrl: createCoverDataUrl(definition),
	fileUrl: `preview://${definition.code}`,
	templateVersion: 1,
	layoutCount: 9,
	checksum: `preview-${definition.code}`,
	manifest: {
		schemaVersion: 2,
		layouts: [
			{ slideId: 'cover', type: 'COVER', capacity: 0, variant: 'STANDARD' },
			{ slideId: 'contents', type: 'CONTENTS', capacity: 0, variant: 'STANDARD' },
			{ slideId: 'transition', type: 'TRANSITION', capacity: 0, variant: 'STANDARD' },
			{ slideId: 'content-1', type: 'CONTENT', capacity: 1, variant: 'TEXT' },
			{ slideId: 'content-2', type: 'CONTENT', capacity: 2, variant: 'TEXT' },
			{ slideId: 'content-3', type: 'CONTENT', capacity: 3, variant: 'TEXT' },
			{ slideId: 'content-4', type: 'CONTENT', capacity: 4, variant: 'TEXT' },
			{ slideId: 'content-visual', type: 'CONTENT', capacity: 0, variant: 'VISUAL' },
			{ slideId: 'end', type: 'END', capacity: 0, variant: 'STANDARD' },
		],
	},
	status: '1',
	sortOrder: index + 1,
	description: definition.description,
	builtIn: '1',
	createBy: 'preview',
	updateBy: 'preview',
	createTime: '2026-07-28 09:00:00',
	updateTime: '2026-07-28 09:00:00',
}));

export function createPreviewAipptFormDefaults(): AipptGenerateFormValue {
	return {
		title: '销售年终报告-AIPPT全功能演示',
		coverSubtitle: '年度经营成果复盘与下一年度行动计划',
		endText: DEFAULT_END_TEXT,
		supplement:
			'面向公司管理层进行年度经营复盘。重点展示销售增长、客户结构、产品成果和区域表现，并给出下一年度目标、重点行动与里程碑。表达应专业、简洁，关键数据使用图表化语言。',
		requirementFile: {
			fileName: '销售年终报告需求说明.md',
			fileUrl: 'preview://requirements/sales-annual-report',
			content:
				'# 销售年终报告\n\n汇报对象：公司管理层\n\n核心内容：年度业绩、客户结构、产品进展、团队建设、风险复盘和下一年度行动计划。',
			characterCount: 76,
		},
		language: 'zh-CN',
		contentStyle: 'WORKPLACE',
		contentPageCount: 12,
		modelName: PREVIEW_AIPPT_MODEL_NAME,
	};
}

export function createPreviewOutline(form: {
	title: string;
	coverSubtitle?: string;
	endText: string;
	contentPageCount: number;
}): AipptOutline {
	const pageDefinitions = [
		{
			section: '年度经营回顾',
			description: '用关键数据还原全年经营表现与增长质量',
			pages: [
				['核心业绩总览', ['全年销售额同比增长 28%，核心目标如期完成', '重点产品收入占比提升至 62%', '经营质量与回款效率同步改善']],
				['季度增长趋势', ['四个季度保持稳定增长', '下半年增速高于上半年', '重点行业贡献主要增量']],
				['客户结构变化', ['战略客户收入占比持续提升', '客户集中度保持在合理区间', '续约率和复购率显著改善']],
				['区域市场表现', ['华东区域保持领先', '华南区域成为新增量来源', '重点城市渠道覆盖持续完善']],
			],
		},
		{
			section: '关键能力建设',
			description: '总结支撑增长的产品、团队和数字化能力',
			pages: [
				['产品创新成果', ['完成三项核心产品升级', '行业解决方案覆盖更多业务场景', '客户反馈进入产品迭代闭环']],
				['营销协同机制', ['市场与销售共建重点线索池', '方案复用率和商机转化率提升', '重大项目采用联合攻坚机制']],
				['团队能力提升', ['完善分层培养与实战训练', '关键岗位人才梯队更加稳定', '绩效目标与业务结果进一步对齐']],
				['数字化运营', ['经营看板覆盖核心指标', '预测、跟进与复盘形成闭环', '数据口径和流程规范进一步统一']],
			],
		},
		{
			section: '下一年度行动计划',
			description: '明确目标、路径、资源和关键里程碑',
			pages: [
				['年度经营目标', ['保持高质量增长并改善利润结构', '提高战略客户与重点产品贡献', '强化现金流和风险管理']],
				['四项重点行动', ['深耕重点行业与标杆客户', '加速产品方案标准化', '提升渠道协同效率', '建设数据驱动的经营体系']],
				['资源配置建议', ['资源向高潜区域和产品倾斜', '补强解决方案与交付岗位', '建立跨部门重点项目机制']],
				['关键里程碑', ['第一季度完成目标分解', '半年度完成重点产品升级', '第三季度形成标杆案例矩阵', '年末完成经营目标复盘']],
			],
		},
	];

	let remaining = form.contentPageCount;
	let pageIndex = 0;
	const sections = pageDefinitions
		.map((definition, sectionIndex) => {
			const pages = definition.pages.slice(0, Math.min(definition.pages.length, remaining));
			remaining -= pages.length;
			return {
				id: `preview-section-${sectionIndex + 1}`,
				title: definition.section,
				description: definition.description,
				pages: pages.map(([title, points]) => ({
					id: `preview-page-${++pageIndex}`,
					title: String(title),
					points: [...(points as string[])],
				})),
			};
		})
		.filter((section) => section.pages.length > 0);

	return {
		title: form.title.trim() || 'AI 演示文稿',
		coverSubtitle: (form.coverSubtitle ?? '').trim(),
		endText: form.endText.trim() || DEFAULT_END_TEXT,
		sections,
	};
}

export function buildPreviewSlides(outline: AipptOutline): AipptSlide[] {
	const slides: AipptSlide[] = [];
	let index = 0;
	slides.push({
		index: ++index,
		type: 'COVER',
		title: outline.title,
		text: outline.coverSubtitle || '本演示文稿由 PIG AI 生成',
	});
	slides.push({
		index: ++index,
		type: 'CONTENTS',
		title: '目录',
		text: outline.sections.map((section, sectionIndex) => `${sectionIndex + 1}. ${section.title}`).join('\n'),
	});
	outline.sections.forEach((section) => {
		slides.push({
			index: ++index,
			type: 'TRANSITION',
			title: section.title,
			text: section.description ?? '',
		});
		section.pages.forEach((page) => {
			slides.push({
				index: ++index,
				type: 'CONTENT',
				title: page.title,
				text: page.points.join('\n'),
				items: page.points.map((point, pointIndex) => ({
					title: pointIndex === 0 ? '关键结论' : `要点 ${pointIndex + 1}`,
					text: point,
				})),
				visual: createTextVisual(),
			});
		});
	});
	slides.push({ index: ++index, type: 'END', title: outline.endText, text: outline.title });
	return slides;
}

export function createPreviewSeedProjects(): AipptProject[] {
	const defaults = createPreviewAipptFormDefaults();
	const businessTemplate = PREVIEW_AIPPT_TEMPLATES[0];
	const governmentTemplate = PREVIEW_AIPPT_TEMPLATES[1];
	const reviewTemplate = PREVIEW_AIPPT_TEMPLATES[2];
	const completeOutline = createPreviewOutline(defaults);
	const completeSlides = buildPreviewSlides(completeOutline);
	const technicalOutline = createPreviewOutline({
		...defaults,
		title: 'HTTP-QUERY-in-Spring-Boot-4.1',
		coverSubtitle: 'Spring Boot 4.1 HTTP 查询能力技术分享',
	});
	const draftOutline = createPreviewOutline({
		...defaults,
		title: 'PIG AI 企业智能化建设方案',
		coverSubtitle: '从场景识别到规模化落地',
	});

	return [
		createProject({
			id: 'preview-complete',
			title: defaults.title,
			status: 'EDITABLE',
			outline: completeOutline,
			slides: completeSlides,
			template: businessTemplate,
			updateTime: '2026-07-28 14:42:35',
		}),
		createProject({
			id: 'preview-review',
			title: technicalOutline.title,
			status: 'DRAFT',
			outline: technicalOutline,
			slides: buildPreviewSlides(technicalOutline),
			template: governmentTemplate,
			updateTime: '2026-07-28 14:09:38',
		}),
		createProject({
			id: 'preview-draft',
			title: draftOutline.title,
			status: 'DRAFT',
			outline: draftOutline,
			slides: [],
			template: reviewTemplate,
			updateTime: '2026-07-28 09:35:12',
		}),
	];
}

export function createPreviewProject(
	form: AipptGenerateFormValue,
	outline: AipptOutline,
	options: {
		id: string;
		template: AipptTemplate | null;
		slides: AipptSlide[];
		status: AipptProject['status'];
		existing?: AipptProject | null;
	}
): AipptProject {
	const now = formatDateTime(new Date());
	const existing = options.existing;
	return {
		id: options.id,
		ownerId: existing?.ownerId ?? 'preview-user',
		deptId: existing?.deptId ?? 'preview-dept',
		creatorName: '演示用户',
		deptName: '产品体验中心',
		title: form.title.trim(),
		coverUrl: options.template?.coverUrl ?? null,
		status: options.status,
		topic: form.title.trim(),
		supplement: form.supplement.trim() || null,
		requirementFileName: form.requirementFile?.fileName ?? null,
		requirementFileUrl: form.requirementFile?.fileUrl ?? null,
		requirementFileContent: form.requirementFile?.content ?? null,
		outline: cloneOutline(outline),
		slidesContent: options.slides.length ? JSON.stringify(options.slides) : null,
		documentUrl: options.status === 'EDITABLE' ? 'preview://generated-pptx' : null,
		documentKey: options.status === 'EDITABLE' ? `preview-${options.id}` : null,
		language: form.language,
		contentStyle: form.contentStyle,
		contentPageCount: form.contentPageCount,
		modelName: form.modelName || PREVIEW_AIPPT_MODEL_NAME,
		templateId: options.template?.id ?? null,
		templateVersion: options.template?.templateVersion ?? null,
		projectVersion: (existing?.projectVersion ?? 0) + 1,
		createBy: existing?.createBy ?? 'preview',
		updateBy: 'preview',
		createTime: existing?.createTime ?? now,
		updateTime: now,
	};
}

export function getPreviewTemplate(id: unknown): AipptTemplate | null {
	return PREVIEW_AIPPT_TEMPLATES.find((template) => String(template.id) === String(id)) ?? null;
}

export function getPreviewTemplatePalette(template: AipptTemplate): PreviewTemplateDefinition {
	return PREVIEW_TEMPLATE_DEFINITIONS.find((definition) => definition.code === template.code) ?? PREVIEW_TEMPLATE_DEFINITIONS[0];
}

export function createPreviewProjectId(): string {
	return `preview-${crypto.randomUUID()}`;
}

function createProject(options: {
	id: string;
	title: string;
	status: AipptProject['status'];
	outline: AipptOutline;
	slides: AipptSlide[];
	template: AipptTemplate;
	updateTime: string;
}): AipptProject {
	return {
		id: options.id,
		ownerId: 'preview-user',
		deptId: 'preview-dept',
		creatorName: '演示用户',
		deptName: '产品体验中心',
		title: options.title,
		coverUrl: options.template.coverUrl,
		status: options.status,
		topic: options.title,
		supplement: '演示模式预置项目',
		requirementFileName: '演示需求说明.md',
		requirementFileUrl: 'preview://requirements/demo',
		requirementFileContent: '用于展示 AIPPT 从需求、大纲、页面生成到 PPTX 导出的完整流程。',
		outline: cloneOutline(options.outline),
		slidesContent: options.slides.length ? JSON.stringify(options.slides) : null,
		documentUrl: options.status === 'EDITABLE' ? 'preview://generated-pptx' : null,
		documentKey: options.status === 'EDITABLE' ? `preview-${options.id}` : null,
		language: 'zh-CN',
		contentStyle: 'WORKPLACE',
		contentPageCount: 12,
		modelName: PREVIEW_AIPPT_MODEL_NAME,
		templateId: options.template.id,
		templateVersion: options.template.templateVersion,
		projectVersion: 1,
		createBy: 'preview',
		updateBy: 'preview',
		createTime: options.updateTime,
		updateTime: options.updateTime,
	};
}

function createTextVisual(): AipptVisualPlan {
	return {
		kind: 'TEXT',
		reason: '演示模式使用结构化文字表达',
		data: null,
		syntax: null,
		reviewStatus: 'NOT_REQUIRED',
		errorMessage: null,
	};
}

function cloneOutline(outline: AipptOutline): AipptOutline {
	return {
		title: outline.title,
		coverSubtitle: outline.coverSubtitle,
		endText: outline.endText,
		sections: outline.sections.map((section) => ({
			id: section.id,
			title: section.title,
			description: section.description,
			pages: section.pages.map((page) => ({
				id: page.id,
				title: page.title,
				points: [...page.points],
			})),
		})),
	};
}

function createCoverDataUrl(definition: PreviewTemplateDefinition): string {
	const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="960" height="540" viewBox="0 0 960 540">
		<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop stop-color="${definition.background}"/><stop offset="1" stop-color="${definition.primary}" stop-opacity=".18"/></linearGradient></defs>
		<rect width="960" height="540" fill="url(#g)"/><rect x="0" y="0" width="18" height="540" fill="${definition.primary}"/>
		<circle cx="790" cy="110" r="150" fill="${definition.primary}" fill-opacity=".12"/><circle cx="860" cy="430" r="210" fill="${definition.accent}" fill-opacity=".12"/>
		<text x="74" y="230" font-family="Microsoft YaHei, sans-serif" font-size="54" font-weight="700" fill="${definition.primary}">${definition.name}</text>
		<text x="76" y="292" font-family="Microsoft YaHei, sans-serif" font-size="24" fill="#526079">PIGX AI PRESENTATION</text>
		<rect x="76" y="340" width="180" height="8" rx="4" fill="${definition.accent}"/>
	</svg>`;
	return `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`;
}

function formatDateTime(value: Date): string {
	const pad = (number: number) => String(number).padStart(2, '0');
	return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())} ${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(
		value.getSeconds()
	)}`;
}
