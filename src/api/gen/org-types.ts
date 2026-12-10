import { i18n } from '/@/i18n';

export const orgTypes = ['user', 'dept', 'role', 'post'];

export const isOrgFormType = (formType?: string) => !!formType?.startsWith('org-');

// formType 存储格式不变：org-dept-multiple ↔ { type: 'dept', multiple: true }
export const parseOrgFormType = (formType: string) => ({
	type: formType.replace(/^org-|-multiple$/g, ''),
	multiple: formType.endsWith('-multiple'),
});
export const toOrgFormType = (type: string, multiple: boolean) => `org-${type}${multiple ? '-multiple' : ''}`;

// 组织字段以 [{id,name}] JSON 存储，需要足够长的字符类字段
export function orgFieldError(field: { formType: string; fieldType: string; fieldComment: string }) {
	if (!isOrgFormType(field.formType)) return undefined;
	if (!/^(?:n?varchar2?|n?char|(?:tiny|medium|long)?text|clob)(?:\(|$)/i.test(field.fieldType))
		return i18n.global.t('orgSelecotr.fieldError', { field: field.fieldComment });
	return undefined;
}
