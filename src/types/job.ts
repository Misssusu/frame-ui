export interface JobRequest {
	name: string;
	handler: string;
	parameters: string;
	cron: string;
	zone: string;
}

export interface Job extends JobRequest {
	id: string;
	enabled: boolean;
	running: boolean;
	nextExecution: number | string | null;
	createdAt: number | string;
}

export interface JobHandler {
	name: string;
	description: string;
}

export interface JobLog {
	id: string;
	jobId: string;
	jobName: string;
	handler: string;
	parameters: string;
	triggerType: 'MANUAL' | 'CRON';
	status: 'RUNNING' | 'SUCCESS' | 'FAILED';
	node: string;
	scheduledAt: number | string;
	startedAt: number | string;
	finishedAt: number | string | null;
	durationMs: number | string | null;
	messages: string | null;
	exception: string | null;
	resultJson: string | null;
}

export interface JobPage<T> {
	records: T[];
	total: number | string;
}
