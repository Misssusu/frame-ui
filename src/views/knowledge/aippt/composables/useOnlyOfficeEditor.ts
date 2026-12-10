import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { onBeforeUnmount, shallowRef } from 'vue';

interface DocsApiWindow extends Window {
	DocsAPI?: { DocEditor: new (elementId: string, config: Record<string, unknown>) => { destroyEditor?: () => void } };
}

let loadedSource = '';
let loader: Promise<void> | null = null;

export function useOnlyOfficeEditor() {
	const editor = shallowRef<{ destroyEditor?: () => void } | null>(null);
	const loading = shallowRef(false);
	let mountVersion = 0;

	async function mount(elementId: string, documentServerUrl: string, config: Record<string, unknown>): Promise<boolean> {
		const currentVersion = ++mountVersion;
		loading.value = true;
		try {
			await loadSdk(`${documentServerUrl.replace(/\/$/, '')}/web-apps/apps/api/documents/api.js`);
			if (currentVersion !== mountVersion) return false;
			destroyEditor();
			const api = (window as DocsApiWindow).DocsAPI;
			if (!api) throw new Error(t('aippt.theLoadedOnlyofficeSdkDoesNotProvideDocsapi'));
			editor.value = new api.DocEditor(elementId, config);
			return true;
		} finally {
			if (currentVersion === mountVersion) loading.value = false;
		}
	}

	function destroy(): void {
		mountVersion++;
		destroyEditor();
		loading.value = false;
	}

	function destroyEditor(): void {
		editor.value?.destroyEditor?.();
		editor.value = null;
	}

	onBeforeUnmount(destroy);
	return { editor, loading, mount, destroy };
}

function loadSdk(source: string): Promise<void> {
	const normalizedSource = new URL(source, document.baseURI).href;
	const previous = document.querySelector<HTMLScriptElement>('script[data-onlyoffice-sdk]');
	if ((window as DocsApiWindow).DocsAPI && previous?.src === normalizedSource) return Promise.resolve();
	if (loader && loadedSource === normalizedSource) return loader;
	loadedSource = normalizedSource;
	loader = new Promise<void>((resolve, reject) => {
		previous?.remove();
		const script = document.createElement('script');
		script.src = normalizedSource;
		script.async = true;
		script.dataset.onlyofficeSdk = 'true';
		script.onload = () => {
			if (!(window as DocsApiWindow).DocsAPI) {
				reject(new Error(t('aippt.theLoadedOnlyofficeSdkDoesNotProvideDocsapi')));
				return;
			}
			resolve();
		};
		script.onerror = () => reject(new Error(t('aippt.failedToLoadTheOnlyofficeSdkCheckDocumentserver')));
		document.head.appendChild(script);
	}).catch((error: unknown) => {
		loader = null;
		loadedSource = '';
		throw error;
	});
	return loader;
}
