export type OrgType = 'user' | 'dept' | 'role' | 'post';
export type OrgValue = string | number | Array<string | number> | null | undefined;
/** 组织字段存储项，与后端 OrgRef 一致：[{ id, name }] */
export interface OrgRef {
	id: string;
	name: string;
}
