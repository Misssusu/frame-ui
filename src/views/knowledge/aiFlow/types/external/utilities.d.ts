export const dateTimeStr: string;

export const NextLoading: {
	done(): void;
};

export const Session: {
	getToken(): string | null;
	getTenant(): string | number | null;
};

export const rule: {
	overLength(rule: unknown, value: unknown, callback: (error?: Error) => void): void;
};

export interface CurrentUser {
	userId?: string | number;
	username?: string;
	avatar?: string;
}

export interface UserInfoStore {
	userInfos?: {
		user?: CurrentUser;
	};
}

export function deleteConversation(conversationId: string): Promise<unknown>;
export function formatDate(date: Date, format: string): string;
export function generateUUID(): string;
export function parseDate(time?: string | number | Date, pattern?: string): string | null;
export function useUserInfo(): UserInfoStore;
