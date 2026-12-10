export interface AipptStorageWriter {
	setItem(key: string, value: string): void;
}

export interface AipptStorageReader {
	getItem(key: string): string | null;
}

export interface AipptStorageRemover {
	removeItem(key: string): void;
}

export function readAipptDraftStorage(storage: AipptStorageReader, key: string): string | null {
	try {
		return storage.getItem(key);
	} catch {
		return null;
	}
}

export function removeAipptDraftStorage(storage: AipptStorageRemover, key: string): boolean {
	try {
		storage.removeItem(key);
		return true;
	} catch {
		return false;
	}
}

export class AipptDraftStorageScheduler {
	private epoch = 0;
	private pending: PendingDraftWrite | null = null;

	schedule(storage: AipptStorageWriter, key: string, value: unknown): () => boolean {
		const pending = { epoch: this.epoch, storage, key, serialized: JSON.stringify(value) };
		this.pending = pending;
		return () => this.execute(pending);
	}

	flushPending(): boolean {
		return this.pending ? this.execute(this.pending) : false;
	}

	invalidate(): void {
		this.epoch += 1;
		this.pending = null;
	}

	private execute(pending: PendingDraftWrite): boolean {
		if (this.pending !== pending || pending.epoch !== this.epoch) return false;
		this.pending = null;
		try {
			pending.storage.setItem(pending.key, pending.serialized);
			return true;
		} catch {
			return false;
		}
	}
}

interface PendingDraftWrite {
	epoch: number;
	storage: AipptStorageWriter;
	key: string;
	serialized: string;
}
