import type { AiDocumentRoleId } from '/@/api/knowledge/aiDocument';

export type DocumentVisibilityMode = 'unrestricted' | 'restricted';

export interface DocumentVisibilityRole {
	id: AiDocumentRoleId;
	name: string;
	deleted?: boolean;
}
