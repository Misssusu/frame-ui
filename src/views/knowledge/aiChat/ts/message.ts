import type { ChatMessage, PrologueItem } from '/@/types/knowledge/chat';
import { useUserInfo } from '/@/stores/userInfo';
import { Session } from '/@/utils/storage';

/**
 * Process a message to extract any thought content enclosed in <think> tags
 * and update the message object accordingly
 */
export function withMessageThought(message: ChatMessage, startTime?: number) {
	const content = message.content;

	// If message already has reasoning_content, calculate thinking time
	if (message.reasoning_content) {
		const thinkingTime = startTime ? ((Date.now() - startTime) / 1000).toFixed(1) : '0.5';
		message.thinking_time = thinkingTime;
		// @ts-ignore - Add isThinking flag
		message.isThinking = false;
		return message;
	}

	const thinkPattern = /<think>(.*?)<\/think>/s;
	const matches = content.match(thinkPattern);

	if (matches) {
		const reasoning_content = matches[1].trim();
		const remainingContent = content.replace(thinkPattern, '').trim();
		message.content = remainingContent;

		if (reasoning_content) {
			// Calculate thinking time
			const thinkingTime = startTime ? ((Date.now() - startTime) / 1000).toFixed(1) : '0.5';

			// @ts-ignore - Add reasoning properties
			message.reasoning_content = reasoning_content;
			message.thinking_time = thinkingTime;
			// @ts-ignore - Add isThinking flag
			message.isThinking = true;
			return message;
		}
	}

	return message;
}

/**
 * 检查字符串是否为 Markdown 数组格式（以 '- ' 开头）
 * @param {string} val - 要检查的字符串
 * @returns {boolean} 是否为 Markdown 数组格式
 */
export const isMdArray = (val: string): boolean => {
	return Boolean(val.match(/^-\s.*/m));
};

/**
 * 解析欢迎消息字符串为 PrologueItem 数组
 * @param {string} welcomeMsg - 欢迎消息字符串
 * @returns {PrologueItem[]} 解析后的 PrologueItem 数组
 */
export const parseWelcomeMessage = (welcomeMsg?: string): PrologueItem[] => {
	const lines = welcomeMsg?.split('\n');
	if (!lines) return [];

	return lines
		.reduce((pre_array: PrologueItem[], current: string, index: number) => {
			const currentObj = isMdArray(current)
				? {
						type: 'question' as const,
						str: current.replace(/^-\s+/, ''),
						index: index,
				  }
				: {
						type: 'md' as const,
						str: current,
						index: index,
				  };
			if (pre_array.length > 0) {
				const pre = pre_array[pre_array.length - 1];
				if (!isMdArray(current) && pre.type === 'md') {
					pre.str = [pre.str, current].join('\n');
					pre.index = index;
					return pre_array;
				} else {
					pre_array.push(currentObj);
				}
			} else {
				pre_array.push(currentObj);
			}
			return pre_array;
		}, [])
		.sort((pre, next) => pre.index - next.index);
};

/**
 * 从会话存储中获取访问令牌
 * @returns {string} 访问令牌
 */
const token = computed(() => {
	return Session.getToken();
});

/**
 * 生成会话存储的key
 * @param {string} knowledgeId - 知识库ID
 * @param {boolean} notime - 是否不包含时间戳
 * @param {string} mcpId - MCP服务ID（可选）
 * @param {string} dataId - 数据ID（可选）
 * @returns {string} 会话存储key
 */
export const generateConversationKey = (knowledgeId: string, notime?: boolean, mcpId?: string, dataId?: string) => {
	// 构建基础key
	let key = `chat-${knowledgeId}-${useUserInfo().userInfos.user.userId}-${token.value}`;
	
	// 如果有mcpId，添加到key中
	if (mcpId) {
		key += `-mcp-${mcpId}`;
	}
	
	// 如果有dataId，添加到key中
	if (dataId) {
		key += `-data-${dataId}`;
	}
	
	// 如果需要时间戳，添加到key末尾
	if (!notime) {
		key += `-${Date.now()}`;
	}
	
	return key;
};

/**
 * 提取Infographic语法
 * 从返回的消息中提取纯净的Infographic语法(去除代码块标记)
 * @param {string} content - 原始消息内容
 * @returns {string} 提取后的纯净语法
 */
export const extractInfographicSyntax = (content: string): string => {
	if (!content) return '';

	// 匹配 ```plain ... ``` 或 ``` ... ``` 代码块
	const codeBlockPattern = /```(?:plain)?\s*([\s\S]*?)```/;
	const matches = content.match(codeBlockPattern);

	if (matches && matches[1]) {
		// 返回代码块内的内容,去除首尾空白
		return matches[1].trim();
	}

	// 如果没有代码块,返回原始内容(去除首尾空白)
	return content.trim();
};