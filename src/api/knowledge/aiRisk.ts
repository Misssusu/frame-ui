import request from '/@/utils/request';
import type { ChatRiskConfig, ChatRiskPreviewInput, ChatRiskPreviewResult } from '/@/types/knowledge/chatRisk';

export function getChatRiskConfig() {
	return request<ChatRiskConfig, { data: ChatRiskConfig }>({ url: '/knowledge/aiRisk', method: 'get' });
}

export function saveChatRiskConfig(data: ChatRiskConfig) {
	return request<ChatRiskConfig, { data: ChatRiskConfig }>({ url: '/knowledge/aiRisk', method: 'put', data });
}

export function previewChatRisk(data: ChatRiskPreviewInput) {
	return request<ChatRiskPreviewResult, { data: ChatRiskPreviewResult }>({ url: '/knowledge/aiRisk/preview', method: 'post', data });
}
