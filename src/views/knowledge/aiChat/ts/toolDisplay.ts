/** 空对象、空数组及空白文本不构成可展示的工具内容；0 和 false 保留。 */
export function toolData(value: unknown): unknown {
	if (typeof value === 'string') {
		const text = value.trim();
		if (!text) return undefined;
		try {
			return toolData(JSON.parse(text));
		} catch {
			return text;
		}
	}
	if (value == null) return undefined;
	if (Array.isArray(value)) {
		const items = value.map(toolData).filter((item) => item !== undefined);
		return items.length ? items : undefined;
	}
	if (typeof value === 'object') {
		const entries = Object.entries(value)
			.sort(([a], [b]) => a.localeCompare(b))
			.map(([key, item]) => [key, toolData(item)] as const)
			.filter(([, item]) => item !== undefined);
		return entries.length ? Object.fromEntries(entries) : undefined;
	}
	return value;
}

export function visibleTools<T extends { name?: unknown; params?: unknown; output?: unknown }>(tools: T[]): T[] {
	const seen = new Set<string>();
	return tools.filter((tool) => {
		if (tool.name === 'question') return false;
		const params = toolData(tool.params);
		const output = toolData(tool.output);
		if (params === undefined && output === undefined) return false;
		const key = JSON.stringify([tool.name, params, output]);
		if (seen.has(key)) return false;
		seen.add(key);
		return true;
	});
}
