/** 识别沙箱文件链接（含模型误写的 outputs/ 链接）；流式编码尚未完整时保留识别结果，但不提供下载路径。 */
export function parseAgentFileLink(href: string, origin: string): { path: string | null } | null {
	let url: URL;
	try {
		url = new URL(href, origin);
	} catch {
		return null;
	}
	const match = url.pathname.match(/\/(?:agent-files|outputs)\/(.*)$/);
	if (url.origin !== origin || !match || url.search || url.hash) return null;
	try {
		return { path: decodeURIComponent(match[1]) || null };
	} catch {
		return { path: null };
	}
}

/** 将沙箱文件链接转换为操作按钮，避免浏览器将其当作前端路由。 */
export function replaceAgentFileLinks(root: HTMLElement, origin: string) {
	for (const anchor of root.querySelectorAll<HTMLAnchorElement>('a[href]')) {
		const file = parseAgentFileLink(anchor.getAttribute('href') || '', origin);
		if (!file?.path) continue;
		const button = document.createElement('button');
		button.type = 'button';
		button.className = 'agent-file-download';
		button.dataset.agentFile = file.path;
		button.textContent = anchor.textContent || file.path.split('/').pop() || file.path;
		anchor.replaceWith(button);
	}
}
