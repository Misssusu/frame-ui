import type { Ref } from 'vue';

export interface DictItem {
	label: string;
	value: string;
}

export function useDict<T extends string>(...keys: T[]): Record<T, Ref<DictItem[]>>;
