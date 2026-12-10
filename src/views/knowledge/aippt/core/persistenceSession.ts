import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
export interface AipptPersistenceSession {
	readonly generation: number;
	readonly tenantId: string;
	readonly userId: string;
	readonly projectId: string;
}

export class AipptPersistenceSessionGate {
	private generation = 0;
	private current: AipptPersistenceSession | null = null;

	begin(tenantId: string, userId: string, projectId: string | number): AipptPersistenceSession {
		this.current = Object.freeze({ generation: ++this.generation, tenantId, userId, projectId: String(projectId) });
		return this.current;
	}

	invalidate(): void {
		this.generation++;
		this.current = null;
	}

	isCurrent(session: AipptPersistenceSession): boolean {
		return this.current === session && session.generation === this.generation;
	}

	assertCurrent(session: AipptPersistenceSession): void {
		if (!this.isCurrent(session)) throw new StaleAipptPersistenceSessionError();
	}
}

export class StaleAipptPersistenceSessionError extends Error {
	constructor() {
		super(t('aippt.theAiPptSaveSessionExpired'));
		this.name = 'StaleAipptPersistenceSessionError';
	}
}
