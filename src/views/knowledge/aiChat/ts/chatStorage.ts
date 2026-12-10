import type { ChatMessage } from '/@/types/knowledge/chat';
import { Local } from '/@/utils/storage';

export const getLocalStorageKeyPrefix = () => {
	return Local.setKey('');
};

export const stripLocalStorageKeyPrefix = (key: string) => {
	const prefix = getLocalStorageKeyPrefix();
	return key.startsWith(prefix) ? key.slice(prefix.length) : key;
};

export const parseChatMessageListFromStorageValue = (value: unknown): ChatMessage[] => {
	if (!value) return [];
	if (Array.isArray(value)) return value as ChatMessage[];

	if (typeof value === 'string') {
		try {
			const parsed = JSON.parse(value) as unknown;
			return Array.isArray(parsed) ? (parsed as ChatMessage[]) : [];
		} catch {
			return [];
		}
	}

	return [];
};

export const getConversationMessagesFromLocal = (conversationId: string): ChatMessage[] => {
	return parseChatMessageListFromStorageValue(Local.get(conversationId));
};
