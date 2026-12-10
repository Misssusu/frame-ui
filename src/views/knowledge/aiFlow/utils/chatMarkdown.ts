import DOMPurify, { type Config } from 'dompurify';
import hljs from 'highlight.js/lib/core';
import bash from 'highlight.js/lib/languages/bash';
import css from 'highlight.js/lib/languages/css';
import java from 'highlight.js/lib/languages/java';
import javascript from 'highlight.js/lib/languages/javascript';
import json from 'highlight.js/lib/languages/json';
import markdown from 'highlight.js/lib/languages/markdown';
import python from 'highlight.js/lib/languages/python';
import scss from 'highlight.js/lib/languages/scss';
import typescript from 'highlight.js/lib/languages/typescript';
import xml from 'highlight.js/lib/languages/xml';
import { marked } from 'marked';

hljs.registerLanguage('javascript', javascript);
hljs.registerLanguage('typescript', typescript);
hljs.registerLanguage('python', python);
hljs.registerLanguage('java', java);
hljs.registerLanguage('xml', xml);
hljs.registerLanguage('css', css);
hljs.registerLanguage('scss', scss);
hljs.registerLanguage('json', json);
hljs.registerLanguage('bash', bash);
hljs.registerLanguage('markdown', markdown);

const renderer = new marked.Renderer();

renderer.code = (code, infoString) => {
	const requestedLanguage = (infoString ?? '').trim().split(/\s+/u)[0]?.toLowerCase() ?? '';
	const language = requestedLanguage && hljs.getLanguage(requestedLanguage) ? requestedLanguage : '';
	const highlighted = language ? hljs.highlight(code, { language }).value : hljs.highlightAuto(code).value;
	const languageClass = language ? ` language-${language.replace(/[^a-z0-9_-]/gu, '')}` : '';

	return `<pre><code class="hljs${languageClass}">${highlighted}</code></pre>\n`;
};

const sanitizeConfig: Config = {
	ALLOWED_TAGS: [
		'a',
		'blockquote',
		'br',
		'code',
		'del',
		'em',
		'h1',
		'h2',
		'h3',
		'h4',
		'h5',
		'h6',
		'hr',
		'img',
		'li',
		'ol',
		'p',
		'pre',
		'span',
		'strong',
		'table',
		'tbody',
		'td',
		'th',
		'thead',
		'tr',
		'ul',
	],
	ALLOWED_ATTR: ['align', 'alt', 'class', 'colspan', 'href', 'rowspan', 'src', 'title'],
	ALLOW_ARIA_ATTR: false,
	ALLOW_DATA_ATTR: false,
	ALLOWED_URI_REGEXP: /^(?:(?:https?|mailto|tel):|(?:\/|#|\.\.?\/))/iu,
};

/**
 * 将不可信 Markdown 转换为受限 HTML。代码高亮由 Marked 12 的 renderer 扩展完成，
 * 最终结果始终经过 DOMPurify 白名单清洗后才允许交给 v-html。
 */
export function renderSafeMarkdown(content: unknown): string {
	if (content === null || content === undefined || content === '') return '';

	const html = marked.parse(String(content), {
		breaks: true,
		gfm: true,
		renderer,
	});

	return DOMPurify.sanitize(String(html), sanitizeConfig);
}
