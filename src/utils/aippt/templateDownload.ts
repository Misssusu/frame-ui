import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
export type AipptTemplateDownloadPlan = { kind: 'same-origin'; requestUrl: string } | { kind: 'cross-origin'; url: string; credentials: 'omit' };

export function planAipptTemplateDownload(fileUrl: string, origin: string): AipptTemplateDownloadPlan {
	const value = fileUrl.trim();
	const containsControlCharacter = Array.from(value).some((character) => {
		const codePoint = character.codePointAt(0) ?? 0;
		return codePoint <= 0x1f || codePoint === 0x7f;
	});
	if (!value || containsControlCharacter || value.includes('\\') || value.startsWith('//'))
		throw new Error(t('aippt.theSystemTemplateFileUrlIsUnsafe'));
	if (!/^https?:\/\//iu.test(value) && !/^\/(?!\/)/u.test(value)) throw new Error(t('aippt.theSystemTemplateFileUrlMustUseHttpHttps'));
	let resolved: URL;
	try {
		resolved = new URL(value, origin);
	} catch {
		throw new Error(t('aippt.invalidSystemTemplateFileUrl'));
	}
	if (resolved.protocol !== 'http:' && resolved.protocol !== 'https:') throw new Error(t('aippt.unsupportedSystemTemplateFileUrlProtocol'));
	if (resolved.hash) throw new Error(t('aippt.theSystemTemplateFileUrlMustNotContainA'));
	const currentOrigin = new URL(origin).origin;
	if (resolved.origin === currentOrigin) return { kind: 'same-origin', requestUrl: `${resolved.pathname}${resolved.search}` };
	return { kind: 'cross-origin', url: resolved.href, credentials: 'omit' };
}
