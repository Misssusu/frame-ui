export interface Dataset {
	id: string;
	name?: string;
	avatarUrl?: string;
	welcomeMsg?: string;
	description?: string;
	placeholder?: string;
	dataId?: string;
	mcpId?: string;
	flowId?: string;
	skillId?: string;
	timestamp?: number;
	display?: boolean;
	ragTraceFlag?: string;
}

export interface ToolInfo {
	name: string;
	params: string;
}

export interface AgentQuestion {
	contentOffset?: number;
	toolOffset?: number;
	id: string;
	status: 'asked' | 'replied' | 'rejected';
	questions: {
		header: string;
		question: string;
		options: { label: string; description: string }[];
		multiple?: boolean;
		custom?: boolean;
	}[];
}

export type SimilarQuestion = string;

export interface AgentInfo {
	agentId?: string;
	name?: string;
	version?: string;
	phase?: string;
	percent?: number;
	status?: string;
	endTime?: number;
	durationMs?: number;
	error?: string;
}

export interface ChatMessage {
	modelName?: string;
	messageKey?: string;
	conversationId?: string;
	role: 'user' | 'assistant' | 'system';
	content: string;
	path?: string;
	time?: string | null;
	datasetId?: string | null;
	extLinks?: ExtLink[] | null;
	websearch?: boolean | null;
	extDetails?: ExtDetails | null;
	reasoning_content?: string | null;
	thinking_time?: string | null;
	chartId?: string | null;
	chartType?: string | null;
	toolInfo?: ToolInfo | null;
	toolInfoList?: ToolInfo[] | null;
	confirmForm?: string | null;
	functionName?: string | null;
	similarQuestions?: SimilarQuestion[] | null;
	similarStatus?: 'idle' | 'loading' | 'success' | 'error';
	infographicSyntax?: string | null;
	infographicStatus?: 'idle' | 'loading' | 'success' | 'error';
	agentInfo?: AgentInfo | null;
	agentQuestions?: AgentQuestion[];
}

export interface ConversationUpdate {
	conversationId: string;
	title: string;
	time?: string | null;
	datasetId?: string | null;
}

export interface PrologueItem {
	type: 'md' | 'question';
	str: string;
	index: number;
}

export interface ExtLink {
	name: string;
	url: string;
	distance: number;
}

export interface ExtDetails {
	funcName?: string;
	mcpId?: string;
	dataId?: string;
	skillId?: string;
	table?: Table;
	files?: File[] | FileBase64[];
	images?: File[] | FileBase64[];
	ragTraceRequested?: boolean;
}

export interface FileBase64 {
	name: string;
	originalName?: string;
	type: string;
	size: number;
	base64?: string;
	url: string;
}

export interface VoiceRecognitionModel {
	id: string;
	name?: string;
	modelName: string;
	provider: string;
	extData?: string;
	defaultModel?: string;
}

export interface Table {
	dsName: string;
	tableNames: string[];
}
