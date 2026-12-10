export interface MessageApi {
	info(message: string): void;
	warning(message: string): void;
	success(message: string): void;
	error(message: string): void;
}

export interface MessageBoxApi {
	info(message: string): Promise<unknown>;
	warning(message: string): Promise<unknown>;
	success(message: string): Promise<unknown>;
	error(message: string): Promise<unknown>;
	confirm(message: string): Promise<unknown>;
	prompt(message: string): Promise<unknown>;
}

export function useMessage(): MessageApi;
export function useMessageBox(): MessageBoxApi;
