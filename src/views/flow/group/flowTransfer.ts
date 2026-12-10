const ORG_TYPES = ['user', 'dept', 'role', 'post'];

const isOrgRef = (value: any) => value && typeof value === 'object' && 'id' in value && ORG_TYPES.includes(value.type);

/** 清空所有人员/部门/角色/岗位引用（审批人、抄送、发起人、条件值、组织选择器默认值），跨环境 ID 不可复用。 */
export const stripOrgRefs = (value: any): any => {
	if (Array.isArray(value)) return value.some(isOrgRef) ? [] : value.map(stripOrgRefs);
	if (value && typeof value === 'object') return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, stripOrgRefs(item)]));
	return value;
};

/** 流程详情转导出文件：不带 flowId、分组、管理员、图标等环境相关字段。 */
export const toFlowFile = (detail: Record<string, any>) => ({
	version: 1,
	name: detail.name,
	remark: detail.remark,
	printTemplate: detail.printTemplate,
	formConfig: stripOrgRefs(JSON.parse(detail.formConfig || '{}')),
	process: stripOrgRefs(JSON.parse(detail.process || '{}')),
});

/** 导入文件转设计草稿 payload，分组、管理员、图标留空由用户在设计器补齐。 */
export const toDraftPayload = (file: Record<string, any>) =>
	JSON.stringify({
		step1: { name: file.name, logo: '', flowId: '', groupId: '', adminList: [], remark: file.remark ?? '', printTemplate: file.printTemplate },
		step2: file.formConfig,
		process: file.process,
		activeStep: 0,
	});
