import PptxGenJS from 'pptxgenjs';
import type { AipptSlide, AipptTemplate } from '/@/types/aippt';
import { getPreviewTemplatePalette } from './previewData';

export async function compilePreviewAipptPptx(slides: readonly AipptSlide[], template: AipptTemplate): Promise<Blob> {
	if (!slides.length) throw new Error('没有可导出的演示文稿页面');
	const palette = getPreviewTemplatePalette(template);
	const pptx = new PptxGenJS();
	pptx.layout = 'LAYOUT_WIDE';
	pptx.author = 'PIGX AI';
	pptx.company = 'PIGX';
	pptx.subject = 'AIPPT 演示模式导出';
	pptx.title = slides[0]?.title || 'AI 演示文稿';
	pptx.theme = {
		headFontFace: 'Microsoft YaHei',
		bodyFontFace: 'Microsoft YaHei',
	};

	slides.forEach((model) => {
		const slide = pptx.addSlide();
		slide.background = { color: color(palette.background) };
		addBranding(pptx, slide, palette.primary, palette.accent, model.index);
		if (model.type === 'COVER') addCover(slide, model, palette.primary, palette.accent);
		if (model.type === 'CONTENTS') addContents(slide, model, palette.primary);
		if (model.type === 'TRANSITION') addTransition(pptx, slide, model, palette.primary, palette.accent);
		if (model.type === 'CONTENT') addContent(pptx, slide, model, palette.primary, palette.accent);
		if (model.type === 'END') addEnd(slide, model, palette.primary);
	});

	return (await pptx.write({ outputType: 'blob' })) as Blob;
}

export function safePreviewPptxFilename(title: string): string {
	return `${title.replace(/[\\/:*?"<>|]/gu, '-').trim() || 'AI演示文稿'}.pptx`;
}

function addBranding(pptx: PptxGenJS, slide: PptxGenJS.Slide, primary: string, accent: string, pageNumber: number): void {
	slide.addShape(pptx.ShapeType.rect, {
		x: 0,
		y: 0,
		w: 0.16,
		h: 7.5,
		fill: { color: color(primary) },
		line: { color: color(primary), transparency: 100 },
	});
	slide.addShape(pptx.ShapeType.line, {
		x: 0.55,
		y: 7.12,
		w: 12.18,
		h: 0,
		line: { color: color(accent), transparency: 60, width: 1 },
	});
	slide.addText(`PIGX AI  ·  ${pageNumber}`, {
		x: 10.8,
		y: 7.16,
		w: 1.8,
		h: 0.18,
		fontFace: 'Microsoft YaHei',
		fontSize: 8,
		color: '8793A6',
		align: 'right',
		margin: 0,
	});
}

function addCover(slide: PptxGenJS.Slide, model: AipptSlide, primary: string, accent: string): void {
	slide.addText(model.title, {
		x: 0.95,
		y: 2.1,
		w: 8.6,
		h: 1.25,
		fontFace: 'Microsoft YaHei',
		fontSize: 30,
		bold: true,
		color: color(primary),
		margin: 0,
		breakLine: false,
		fit: 'shrink',
	});
	slide.addText(model.text || '本演示文稿由 PIG AI 生成', {
		x: 1,
		y: 3.55,
		w: 7.5,
		h: 0.45,
		fontFace: 'Microsoft YaHei',
		fontSize: 16,
		color: '526079',
		margin: 0,
		fit: 'shrink',
	});
	slide.addShape('ellipse', {
		x: 9.15,
		y: 1.35,
		w: 2.8,
		h: 2.8,
		fill: { color: color(primary), transparency: 84 },
		line: { color: color(primary), transparency: 100 },
	});
	slide.addShape('ellipse', {
		x: 10.1,
		y: 3.2,
		w: 2.2,
		h: 2.2,
		fill: { color: color(accent), transparency: 78 },
		line: { color: color(accent), transparency: 100 },
	});
}

function addContents(slide: PptxGenJS.Slide, model: AipptSlide, primary: string): void {
	addPageTitle(slide, model.title, primary);
	const entries = (model.text || '').split('\n').filter(Boolean);
	entries.forEach((entry, index) => {
		slide.addText(String(index + 1).padStart(2, '0'), {
			x: 1.05,
			y: 1.55 + index * 0.95,
			w: 0.65,
			h: 0.42,
			fontFace: 'Microsoft YaHei',
			fontSize: 18,
			bold: true,
			color: color(primary),
			margin: 0,
		});
		slide.addText(entry.replace(/^\d+\.\s*/u, ''), {
			x: 1.85,
			y: 1.48 + index * 0.95,
			w: 8.8,
			h: 0.5,
			fontFace: 'Microsoft YaHei',
			fontSize: 18,
			color: '26344E',
			margin: 0,
			fit: 'shrink',
		});
	});
}

function addTransition(pptx: PptxGenJS, slide: PptxGenJS.Slide, model: AipptSlide, primary: string, accent: string): void {
	slide.addShape(pptx.ShapeType.roundRect, {
		x: 1.05,
		y: 1.45,
		w: 10.9,
		h: 4.25,
		rectRadius: 0.08,
		fill: { color: color(primary), transparency: 91 },
		line: { color: color(primary), transparency: 74, width: 1.2 },
	});
	slide.addText(model.title, {
		x: 1.65,
		y: 2.55,
		w: 8.9,
		h: 0.82,
		fontFace: 'Microsoft YaHei',
		fontSize: 28,
		bold: true,
		color: color(primary),
		margin: 0,
		align: 'center',
		fit: 'shrink',
	});
	slide.addText(model.text || '', {
		x: 2.1,
		y: 3.58,
		w: 8,
		h: 0.55,
		fontFace: 'Microsoft YaHei',
		fontSize: 15,
		color: '526079',
		margin: 0,
		align: 'center',
		fit: 'shrink',
	});
	slide.addShape(pptx.ShapeType.line, {
		x: 5.35,
		y: 4.45,
		w: 2.3,
		h: 0,
		line: { color: color(accent), width: 3 },
	});
}

function addContent(pptx: PptxGenJS, slide: PptxGenJS.Slide, model: AipptSlide, primary: string, accent: string): void {
	addPageTitle(slide, model.title, primary);
	const items = model.items?.length
		? model.items
		: (model.text || '')
				.split('\n')
				.filter(Boolean)
				.map((text, index) => ({ title: `要点 ${index + 1}`, text }));
	const rowHeight = Math.min(1.12, 4.8 / Math.max(1, items.length));
	items.slice(0, 5).forEach((item, index) => {
		const y = 1.45 + index * rowHeight;
		slide.addShape(pptx.ShapeType.roundRect, {
			x: 1.02,
			y,
			w: 0.16,
			h: Math.min(0.68, rowHeight - 0.16),
			fill: { color: color(index === 0 ? accent : primary) },
			line: { color: color(primary), transparency: 100 },
		});
		slide.addText(item.title, {
			x: 1.42,
			y: y - 0.02,
			w: 2.25,
			h: 0.34,
			fontFace: 'Microsoft YaHei',
			fontSize: 14,
			bold: true,
			color: '26344E',
			margin: 0,
			fit: 'shrink',
		});
		slide.addText(item.text, {
			x: 3.85,
			y: y - 0.02,
			w: 7.65,
			h: Math.min(0.72, rowHeight - 0.08),
			fontFace: 'Microsoft YaHei',
			fontSize: 13,
			color: '526079',
			margin: 0,
			breakLine: false,
			fit: 'shrink',
		});
	});
}

function addEnd(slide: PptxGenJS.Slide, model: AipptSlide, primary: string): void {
	slide.addText(model.title || '感谢观看', {
		x: 1.1,
		y: 2.65,
		w: 10.9,
		h: 0.9,
		fontFace: 'Microsoft YaHei',
		fontSize: 34,
		bold: true,
		color: color(primary),
		margin: 0,
		align: 'center',
	});
	slide.addText(model.text || '', {
		x: 2.1,
		y: 3.68,
		w: 8.9,
		h: 0.4,
		fontFace: 'Microsoft YaHei',
		fontSize: 14,
		color: '6B778C',
		margin: 0,
		align: 'center',
	});
}

function addPageTitle(slide: PptxGenJS.Slide, title: string, primary: string): void {
	slide.addText(title, {
		x: 0.95,
		y: 0.52,
		w: 10.85,
		h: 0.58,
		fontFace: 'Microsoft YaHei',
		fontSize: 23,
		bold: true,
		color: color(primary),
		margin: 0,
		fit: 'shrink',
	});
}

function color(value: string): string {
	return value.replace(/^#/u, '').toUpperCase();
}
