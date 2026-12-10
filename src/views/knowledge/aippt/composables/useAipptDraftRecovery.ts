import { useDebounceFn } from '@vueuse/core';
import { computed, onUnmounted, toValue, watch, type MaybeRefOrGetter } from 'vue';
import type { AipptGenerateFormValue, AipptOutline } from '/@/types/aippt';
import { AipptDraftStorageScheduler, readAipptDraftStorage, removeAipptDraftStorage } from '../core/draftStorageScheduler';

const STORAGE_PREFIX = 'aippt:draft';

export interface AipptLocalDraft {
	form: AipptGenerateFormValue;
	outline: AipptOutline | null;
	updatedAt: number;
}

export interface AipptDraftRecoveryOptions {
	userId: string;
	projectId?: MaybeRefOrGetter<string | undefined>;
}

export function useAipptDraftRecovery(options: AipptDraftRecoveryOptions) {
	const enabled = Boolean(options.userId);
	const storageKey = computed(() => `${STORAGE_PREFIX}:${options.userId}:${toValue(options.projectId) || 'new'}`);
	const scheduler = new AipptDraftStorageScheduler();
	const commitScheduled = useDebounceFn((write: () => boolean) => write(), 600);

	function read(): AipptLocalDraft | null {
		if (!enabled) return null;
		try {
			const raw = readAipptDraftStorage(localStorage, storageKey.value);
			if (!raw) return null;
			const value = JSON.parse(raw) as unknown;
			if (!isLocalDraft(value)) {
				clear();
				return null;
			}
			return value;
		} catch {
			clear();
			return null;
		}
	}

	function saveNow(form: AipptGenerateFormValue, outline: AipptOutline | null): void {
		if (!enabled) return;
		scheduler.invalidate();
		const write = createStorageWrite(createDraft(form, outline));
		write?.();
	}

	function save(form: AipptGenerateFormValue, outline: AipptOutline | null): void {
		if (!enabled) return;
		const write = createStorageWrite(createDraft(form, outline));
		if (write) commitScheduled(write);
	}

	function createStorageWrite(draft: AipptLocalDraft): (() => boolean) | null {
		try {
			return scheduler.schedule(localStorage, storageKey.value, draft);
		} catch {
			return null;
		}
	}

	function clear(): void {
		if (!enabled) return;
		scheduler.invalidate();
		try {
			removeAipptDraftStorage(localStorage, storageKey.value);
		} catch {
			// 本地存储不可用时只放弃恢复，不影响生成主流程。
		}
	}

	function dispose(): void {
		scheduler.flushPending();
		scheduler.invalidate();
	}

	watch(storageKey, () => {
		scheduler.invalidate();
	});
	onUnmounted(dispose);

	return { storageKey, read, save, saveNow, clear, dispose };
}

function createDraft(form: AipptGenerateFormValue, outline: AipptOutline | null): AipptLocalDraft {
	return {
		form: cloneForm(form),
		outline: outline ? cloneOutline(outline) : null,
		updatedAt: Date.now(),
	};
}

function cloneForm(form: AipptGenerateFormValue): AipptGenerateFormValue {
	return {
		title: form.title,
		coverSubtitle: form.coverSubtitle,
		endText: form.endText,
		supplement: form.supplement,
		language: form.language,
		contentStyle: form.contentStyle,
		contentPageCount: form.contentPageCount,
		modelName: form.modelName,
	};
}

function cloneOutline(outline: AipptOutline): AipptOutline {
	return {
		title: outline.title,
		coverSubtitle: outline.coverSubtitle,
		endText: outline.endText,
		sections: outline.sections.map((section) => ({
			id: section.id,
			title: section.title,
			description: section.description,
			pages: section.pages.map((page) => ({ id: page.id, title: page.title, points: [...page.points] })),
		})),
	};
}

function isLocalDraft(value: unknown): value is AipptLocalDraft {
	if (!isRecord(value) || !isRecord(value.form)) return false;
	const form = value.form;
	return (
		typeof form.title === 'string' &&
		typeof form.coverSubtitle === 'string' &&
		typeof form.endText === 'string' &&
		typeof form.supplement === 'string' &&
		(form.language === 'zh-CN' || form.language === 'en') &&
		['GENERAL', 'ACADEMIC', 'WORKPLACE', 'EDUCATION', 'MARKETING'].includes(String(form.contentStyle)) &&
		[8, 12, 16, 20].includes(Number(form.contentPageCount)) &&
		typeof form.modelName === 'string' &&
		(value.outline === null || isOutline(value.outline)) &&
		typeof value.updatedAt === 'number'
	);
}

function isOutline(value: unknown): value is AipptOutline {
	return (
		isRecord(value) &&
		typeof value.title === 'string' &&
		typeof value.endText === 'string' &&
		Array.isArray(value.sections) &&
		value.sections.every(
			(section) =>
				isRecord(section) &&
				typeof section.id === 'string' &&
				typeof section.title === 'string' &&
				Array.isArray(section.pages) &&
				section.pages.every(
					(page) =>
						isRecord(page) &&
						typeof page.id === 'string' &&
						typeof page.title === 'string' &&
						Array.isArray(page.points) &&
						page.points.every((point) => typeof point === 'string')
				)
		)
	);
}

function isRecord(value: unknown): value is Record<string, unknown> {
	return typeof value === 'object' && value !== null && !Array.isArray(value);
}
