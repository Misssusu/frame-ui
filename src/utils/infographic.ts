import { Infographic } from '@antv/infographic';

const SVG_NAMESPACE = 'http://www.w3.org/2000/svg';
const XML_NAMESPACE = 'http://www.w3.org/XML/1998/namespace';

export async function renderInfographicSvg(syntax: string, width = 1000, height = 420): Promise<string> {
	if (!syntax.trim()) throw new Error('信息图生成语法不能为空');
	const container = document.createElement('div');
	container.style.cssText = `position:fixed;left:-12000px;top:0;width:${width}px;height:${height}px;overflow:hidden;`;
	document.body.appendChild(container);
	const infographic = new Infographic({ container, width, height });
	try {
		await infographic.render(withoutTitle(syntax));
		const svg = container.querySelector('svg');
		if (!svg) throw new Error('信息图渲染结果中没有 SVG');
		svg.setAttribute('width', String(width));
		svg.setAttribute('height', String(height));
		if (!svg.hasAttribute('viewBox')) svg.setAttribute('viewBox', `0 0 ${width} ${height}`);
		assertSelfContainedSvg(svg);
		replaceForeignObjectText(svg);
		return new XMLSerializer().serializeToString(svg);
	} finally {
		infographic.destroy();
		container.remove();
	}
}

export async function renderInfographicPng(syntax: string, width = 1000, height = 420): Promise<Blob> {
	const svg = await renderInfographicSvg(syntax, width, height);
	const svgBlob = new Blob([svg], { type: 'image/svg+xml;charset=utf-8' });
	const url = URL.createObjectURL(svgBlob);
	try {
		const image = await loadImage(url);
		const canvas = document.createElement('canvas');
		canvas.width = width * 2;
		canvas.height = height * 2;
		const context = canvas.getContext('2d');
		if (!context) throw new Error('浏览器不支持信息图 PNG 渲染');
		context.fillStyle = '#ffffff';
		context.fillRect(0, 0, canvas.width, canvas.height);
		context.drawImage(image, 0, 0, canvas.width, canvas.height);
		return await canvasBlob(canvas);
	} finally {
		URL.revokeObjectURL(url);
	}
}

function withoutTitle(syntax: string): string {
	return syntax
		.split(/\r?\n/gu)
		.filter((line) => !/^ {2}title(?:\s|$)/u.test(line))
		.join('\n');
}

function loadImage(url: string): Promise<HTMLImageElement> {
	return new Promise((resolve, reject) => {
		const image = new Image();
		image.onload = () => resolve(image);
		image.onerror = () => reject(new Error('信息图 SVG 无法转换为图片'));
		image.src = url;
	});
}

function canvasBlob(canvas: HTMLCanvasElement): Promise<Blob> {
	return new Promise((resolve, reject) => {
		canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('信息图 PNG 生成失败'))), 'image/png', 1);
	});
}

function replaceForeignObjectText(svg: SVGElement): void {
	for (const foreignObject of Array.from(svg.querySelectorAll('foreignObject'))) {
		const content = foreignObject.querySelector<HTMLElement>('span, div');
		const lines = (content?.textContent ?? foreignObject.textContent ?? '')
			.split(/\r?\n/gu)
			.map((line) => line.replace(/\s+/gu, ' ').trim())
			.filter(Boolean);
		if (!lines.length) continue;
		const x = numericAttribute(foreignObject, 'x');
		const y = numericAttribute(foreignObject, 'y');
		const width = numericAttribute(foreignObject, 'width');
		const height = numericAttribute(foreignObject, 'height');
		const horizontalAlign = foreignObject.getAttribute('data-horizontal-align')?.toUpperCase();
		const verticalAlign = foreignObject.getAttribute('data-vertical-align')?.toUpperCase();
		const computedStyle = content ? window.getComputedStyle(content) : undefined;
		const fontSize = cssPixels(computedStyle?.fontSize || content?.style.fontSize, 14);
		const lineHeight = cssLineHeight(computedStyle?.lineHeight || content?.style.lineHeight, fontSize);
		const textX = horizontalAlign === 'CENTER' ? x + width / 2 : horizontalAlign === 'RIGHT' ? x + width : x;
		const textAnchor = horizontalAlign === 'CENTER' ? 'middle' : horizontalAlign === 'RIGHT' ? 'end' : 'start';
		const textHeight = fontSize + Math.max(0, lines.length - 1) * lineHeight;
		const firstBaseline =
			verticalAlign === 'MIDDLE'
				? y + (height - textHeight) / 2 + fontSize
				: verticalAlign === 'BOTTOM'
				? y + height - textHeight + fontSize
				: y + fontSize;
		const text = document.createElementNS(SVG_NAMESPACE, 'text');
		text.setAttribute('x', String(textX));
		text.setAttribute('y', String(firstBaseline));
		text.setAttribute('fill', computedStyle?.color || content?.style.color || '#262626');
		text.setAttribute('font-family', computedStyle?.fontFamily || content?.style.fontFamily || 'Microsoft YaHei, PingFang SC, sans-serif');
		text.setAttribute('font-size', String(fontSize));
		text.setAttribute('font-weight', computedStyle?.fontWeight || content?.style.fontWeight || '400');
		text.setAttribute('text-anchor', textAnchor);
		text.setAttributeNS(XML_NAMESPACE, 'xml:space', 'preserve');
		lines.forEach((line, index) => {
			const tspan = document.createElementNS(SVG_NAMESPACE, 'tspan');
			tspan.setAttribute('x', String(textX));
			tspan.setAttribute('y', String(firstBaseline + index * lineHeight));
			tspan.textContent = line;
			text.appendChild(tspan);
		});
		foreignObject.replaceWith(text);
	}
}

function numericAttribute(element: Element, name: string): number {
	const value = Number.parseFloat(element.getAttribute(name) ?? '0');
	return Number.isFinite(value) ? value : 0;
}

function cssPixels(value: string | undefined, fallback: number): number {
	const parsed = Number.parseFloat(value ?? '');
	return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function cssLineHeight(value: string | undefined, fontSize: number): number {
	const parsed = Number.parseFloat(value ?? '');
	if (!Number.isFinite(parsed) || parsed <= 0) return fontSize * 1.2;
	return value?.trim().endsWith('px') ? parsed : parsed * fontSize;
}

function assertSelfContainedSvg(svg: SVGElement): void {
	if (svg.querySelector('script, iframe, object, embed, link, meta, base, form, input, button, video, audio')) {
		throw new Error('信息图包含不允许的可执行内容');
	}
	for (const style of Array.from(svg.querySelectorAll('style'))) {
		if (/(?:javascript:|@import|url\s*\(\s*['"]?(?:https?:)?\/\/)/iu.test(style.textContent ?? '')) {
			throw new Error('信息图包含外部资源或可执行样式');
		}
	}
	for (const element of Array.from(svg.querySelectorAll('*'))) {
		for (const attribute of Array.from(element.attributes)) {
			const name = attribute.name.toLowerCase();
			const value = attribute.value.trim().toLowerCase();
			if (name.startsWith('on') || value.startsWith('javascript:')) throw new Error('信息图包含不允许的可执行属性');
			if ((name === 'href' || name.endsWith(':href') || name === 'src') && /^(?:https?:)?\/\//u.test(value)) {
				throw new Error('信息图包含外部资源地址');
			}
		}
	}
}
