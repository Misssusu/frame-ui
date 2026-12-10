import type { Bookmark, Editor as TinyMceEditor } from '/@/types/vendor/tinymce';

export const PROOFREAD_ANNOTATION_TYPE = 'proofread-hit';
export const PROOFREAD_ANNOTATION_CLASS = 'proofread-annotation';
export const PROOFREAD_ACTIVE_ANNOTATION_CLASS = 'proofread-annotation--active';

const PROOFREAD_BLOCK_ATTRIBUTE = 'data-proofread-block-id';
const PROOFREAD_HIT_ATTRIBUTE = 'data-proofread-hit-id';
const TINYMCE_ANNOTATION_CLASS = 'mce-annotation';
const TINYMCE_ANNOTATION_ATTRIBUTE = 'data-mce-annotation';
const TINYMCE_ANNOTATION_UID_ATTRIBUTE = 'data-mce-annotation-uid';
const TINYMCE_ACTIVE_ANNOTATION_ATTRIBUTE = 'data-mce-annotation-active';
const TINYMCE_ANNOTATION_CLASSES_ATTRIBUTE = 'data-mce-annotation-classes';
const TINYMCE_ANNOTATION_ATTRIBUTES_ATTRIBUTE = 'data-mce-annotation-attrs';
const TINYMCE_BOGUS_ATTRIBUTE = 'data-mce-bogus';
const TEXT_NODE = 3;
const SHOW_TEXT = 4;
const DOCUMENT_POSITION_PRECEDING = 2;
const DOCUMENT_POSITION_FOLLOWING = 4;

export type AnnotationHit = {
	id: string;
	blockId?: string;
	blockOrder?: number;
	startOffset?: number;
	endOffset?: number;
	text: string;
	contextBefore?: string;
	contextAfter?: string;
	anchorStatus: string;
	handleStatus: string;
};

export type AnnotationApplyResult = {
	appliedIds: string[];
	affectedIds: string[];
	invalidIds: string[];
	anchorUpdates: AnnotationAnchorUpdate[];
};

export type AnnotationAnchorUpdate = {
	id: string;
	startOffset: number;
	endOffset: number;
};

export type RecoveredAnnotationAnchor = AnnotationAnchorUpdate & {
	blockId: string;
	blockOrder: number;
};

export type AnnotationAppliedEdit = {
	hit: AnnotationHit;
	replacement: string;
};

export type AnnotationValidationReason = 'MATCH' | 'NOT_ATTACHED' | 'ANNOTATION_MISSING' | 'TEXT_CHANGED';

export type AnnotationValidation = {
	valid: boolean;
	expectedText: string;
	actualText: string | null;
	reason: AnnotationValidationReason;
};

export type AnnotationReplacementResolver = string | ((hit: AnnotationHit) => string | null | undefined);
export type ActiveHitListener = (hitId: string | null) => void;
export type ManualHitListener = (hitId: string) => void;
export type AnchorUpdateListener = (updates: readonly AnnotationAnchorUpdate[]) => void;

export type ProofreadAnnotationsApi = {
	attach: (editor: TinyMceEditor, onActiveHit: ActiveHitListener, onManualHit?: ManualHitListener, onAnchorUpdates?: AnchorUpdateListener) => void;
	render: (hits: readonly AnnotationHit[]) => string[];
	activate: (hitId: string) => boolean;
	clear: () => void;
	applyOne: (hit: AnnotationHit, replacement: string, allPendingHits: readonly AnnotationHit[]) => AnnotationApplyResult;
	applyMany: (
		targetHits: readonly AnnotationHit[],
		replacement: AnnotationReplacementResolver,
		allPendingHits: readonly AnnotationHit[]
	) => AnnotationApplyResult;
	getAnnotationText: (hitId: string) => string | null;
	getCleanHtml: () => string;
	restoreAfterHistory: () => void;
	validate: (hit: AnnotationHit) => AnnotationValidation;
	detach: () => void;
};

type TextPoint = {
	node: Text;
	offset: number;
};

type ResolvedApplication = {
	hit: AnnotationHit;
	range: Range;
	replacement: string;
	firstNode: Element;
};

type MutableUndoLevel = {
	type: 'complete' | 'fragmented';
	content: string;
	fragments: string[] | null;
	bookmark?: Bookmark | null;
};

type BeforeAddUndoEvent = {
	level: MutableUndoLevel;
	lastLevel?: MutableUndoLevel;
};

type DomPoint = {
	container: Node;
	offset: number;
};

type PathBookmark = Extract<Bookmark, { start: number[] }>;

const normalizeStatus = (status: string) => status.trim().toUpperCase();

const isPendingHit = (hit: AnnotationHit) => normalizeStatus(hit.handleStatus) === 'PENDING';

const isRenderableHit = (hit: AnnotationHit) => isPendingHit(hit) && normalizeStatus(hit.anchorStatus) === 'LOCATED';

const isValidOffset = (offset: number | undefined): offset is number =>
	typeof offset === 'number' && Number.isFinite(offset) && Number.isInteger(offset) && offset >= 0;

const getHitSpan = (hit: AnnotationHit) => {
	if (!hit.blockId || !isValidOffset(hit.startOffset) || !isValidOffset(hit.endOffset) || hit.startOffset >= hit.endOffset) {
		return null;
	}
	return { blockId: hit.blockId, start: hit.startOffset, end: hit.endOffset };
};

const hitsOverlap = (left: AnnotationHit, right: AnnotationHit) => {
	const leftSpan = getHitSpan(left);
	const rightSpan = getHitSpan(right);
	return (
		leftSpan !== null &&
		rightSpan !== null &&
		leftSpan.blockId === rightSpan.blockId &&
		leftSpan.start < rightSpan.end &&
		rightSpan.start < leftSpan.end
	);
};

const hasSameAnchor = (left: AnnotationHit | undefined, right: AnnotationHit) =>
	left !== undefined &&
	left.blockId === right.blockId &&
	left.blockOrder === right.blockOrder &&
	left.startOffset === right.startOffset &&
	left.endOffset === right.endOffset &&
	left.text === right.text;

const uniqueHits = (hits: readonly AnnotationHit[]) => {
	const seen = new Set<string>();
	return hits.filter((hit) => {
		if (!hit.id || seen.has(hit.id)) return false;
		seen.add(hit.id);
		return true;
	});
};

export const rebasePendingHitAnchors = (
	pendingHits: readonly AnnotationHit[],
	appliedEdits: readonly AnnotationAppliedEdit[]
): AnnotationAnchorUpdate[] => {
	const validEdits = appliedEdits
		.map((edit) => ({ ...edit, span: getHitSpan(edit.hit) }))
		.filter((edit): edit is AnnotationAppliedEdit & { span: NonNullable<ReturnType<typeof getHitSpan>> } => edit.span !== null);
	const appliedIds = new Set(validEdits.map((edit) => edit.hit.id));

	return uniqueHits(pendingHits).flatMap((hit) => {
		const span = getHitSpan(hit);
		if (!span || !isPendingHit(hit) || appliedIds.has(hit.id)) return [];
		const sameBlockEdits = validEdits.filter((edit) => edit.span.blockId === span.blockId);
		if (!sameBlockEdits.length || sameBlockEdits.some((edit) => hitsOverlap(hit, edit.hit))) return [];
		const delta = sameBlockEdits.reduce(
			(total, edit) => total + (edit.span.end <= span.start ? edit.replacement.length - (edit.span.end - edit.span.start) : 0),
			0
		);
		if (!delta) return [];
		return [{ id: hit.id, startOffset: span.start + delta, endOffset: span.end + delta }];
	});
};

export const getBlockLocalAnchorFromRange = (range: Range): (Omit<AnnotationAnchorUpdate, 'id'> & { blockId: string }) | null => {
	const startElement = range.startContainer.nodeType === 1 ? (range.startContainer as Element) : range.startContainer.parentElement;
	const endElement = range.endContainer.nodeType === 1 ? (range.endContainer as Element) : range.endContainer.parentElement;
	const startBlock = startElement?.closest<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`) ?? null;
	const endBlock = endElement?.closest<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`) ?? null;
	const blockId = startBlock?.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE) ?? '';
	const doc = range.startContainer.ownerDocument;
	if (!startBlock || startBlock !== endBlock || !blockId || !doc) return null;

	try {
		const prefix = doc.createRange();
		prefix.selectNodeContents(startBlock);
		prefix.setEnd(range.startContainer, range.startOffset);
		const startOffset = prefix.toString().length;
		return { blockId, startOffset, endOffset: startOffset + range.toString().length };
	} catch {
		return null;
	}
};

const compareNodes = (left: Node, right: Node) => {
	if (left === right) return 0;
	const position = left.compareDocumentPosition(right);
	if (position & DOCUMENT_POSITION_FOLLOWING) return -1;
	if (position & DOCUMENT_POSITION_PRECEDING) return 1;
	return 0;
};

const sortElementsInDocumentOrder = (nodes: readonly Element[]) => [...nodes].sort(compareNodes);

const getBlockElementFromRoot = (root: HTMLElement, blockId: string) => {
	if (root.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE) === blockId) return root;
	return (
		Array.from(root.querySelectorAll<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`)).find(
			(block) => block.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE) === blockId
		) ?? null
	);
};

const getBlockElement = (editor: TinyMceEditor, blockId: string) => {
	const body = editor.getBody();
	return body ? getBlockElementFromRoot(body, blockId) : null;
};

const findExactTextOffsets = (text: string, quote: string) => {
	if (!quote) return [];
	const offsets: number[] = [];
	let searchFrom = 0;
	while (searchFrom <= text.length - quote.length) {
		const offset = text.indexOf(quote, searchFrom);
		if (offset < 0) break;
		offsets.push(offset);
		searchFrom = offset + 1;
	}
	return offsets;
};

const hasAdjacentContext = (text: string, startOffset: number, quoteLength: number, before?: string, after?: string) => {
	const beforeMatches = !before || (startOffset >= before.length && text.slice(startOffset - before.length, startOffset) === before);
	const endOffset = startOffset + quoteLength;
	const afterMatches = !after || text.slice(endOffset, endOffset + after.length) === after;
	return beforeMatches && afterMatches;
};

export const recoverUnresolvedExactAnchors = (root: HTMLElement | null, hits: readonly AnnotationHit[]): RecoveredAnnotationAnchor[] => {
	if (!root) return [];
	const blocks = [
		...(root.hasAttribute(PROOFREAD_BLOCK_ATTRIBUTE) ? [root] : []),
		...Array.from(root.querySelectorAll<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`)),
	];
	const blockOrder = new Map<string, number>();
	blocks.forEach((block, index) => {
		const blockId = block.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE);
		if (blockId && !blockOrder.has(blockId)) blockOrder.set(blockId, index);
	});

	return uniqueHits(hits).flatMap((hit) => {
		if (normalizeStatus(hit.anchorStatus) !== 'UNRESOLVED' || !hit.blockId || !hit.text) return [];
		const block = getBlockElementFromRoot(root, hit.blockId);
		const order = blockOrder.get(hit.blockId);
		if (!block || order === undefined) return [];
		const blockText = block.textContent ?? '';
		let offsets = findExactTextOffsets(blockText, hit.text);
		if (offsets.length > 1) {
			offsets = offsets.filter((offset) => hasAdjacentContext(blockText, offset, hit.text.length, hit.contextBefore, hit.contextAfter));
		}
		if (offsets.length !== 1) return [];
		const startOffset = offsets[0];
		return [{ id: hit.id, blockId: hit.blockId, blockOrder: order, startOffset, endOffset: startOffset + hit.text.length }];
	});
};

const collectTextNodes = (doc: Document, root: Node) => {
	const nodes: Text[] = [];
	const walker = doc.createTreeWalker(root, doc.defaultView?.NodeFilter?.SHOW_TEXT ?? SHOW_TEXT);
	while (walker.nextNode()) {
		if (walker.currentNode.nodeType === TEXT_NODE) nodes.push(walker.currentNode as Text);
	}
	return nodes;
};

const resolveTextPoint = (nodes: readonly Text[], targetOffset: number, forwardAtBoundary: boolean): TextPoint | null => {
	let consumed = 0;
	for (let index = 0; index < nodes.length; index += 1) {
		const node = nodes[index];
		const length = node.data.length;
		const nodeEnd = consumed + length;
		if (targetOffset < nodeEnd) return { node, offset: targetOffset - consumed };
		if (targetOffset === nodeEnd) {
			if (forwardAtBoundary && index < nodes.length - 1) {
				consumed = nodeEnd;
				continue;
			}
			return { node, offset: length };
		}
		consumed = nodeEnd;
	}
	return null;
};

const createBlockLocalRange = (editor: TinyMceEditor, hit: AnnotationHit) => {
	const span = getHitSpan(hit);
	const doc = editor.getDoc();
	if (!span || !doc) return null;
	const block = getBlockElement(editor, span.blockId);
	if (!block) return null;

	const textNodes = collectTextNodes(doc, block);
	const textLength = textNodes.reduce((total, node) => total + node.data.length, 0);
	if (span.end > textLength) return null;
	const start = resolveTextPoint(textNodes, span.start, true);
	const end = resolveTextPoint(textNodes, span.end, false);
	if (!start || !end) return null;

	try {
		const range = doc.createRange();
		range.setStart(start.node, start.offset);
		range.setEnd(end.node, end.offset);
		return range.collapsed ? null : range;
	} catch {
		return null;
	}
};

const escapePlainText = (value: string) =>
	value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;');

const splitAnnotationMetadata = (value: string | null) =>
	(value ?? '')
		.split(',')
		.map((item) => item.trim())
		.filter(Boolean);

const removeProofreadAnnotationMetadata = (node: HTMLElement) => {
	const decoratorClasses = splitAnnotationMetadata(node.getAttribute(TINYMCE_ANNOTATION_CLASSES_ATTRIBUTE)).flatMap((item) =>
		item.split(/\s+/).filter(Boolean)
	);
	const decoratorAttributes = splitAnnotationMetadata(node.getAttribute(TINYMCE_ANNOTATION_ATTRIBUTES_ATTRIBUTE));
	decoratorAttributes.forEach((attribute) => node.removeAttribute(attribute));
	[TINYMCE_ANNOTATION_CLASS, PROOFREAD_ANNOTATION_CLASS, PROOFREAD_ACTIVE_ANNOTATION_CLASS, ...decoratorClasses].forEach((className) =>
		node.classList.remove(className)
	);
	[
		TINYMCE_ANNOTATION_ATTRIBUTE,
		TINYMCE_ANNOTATION_UID_ATTRIBUTE,
		TINYMCE_ACTIVE_ANNOTATION_ATTRIBUTE,
		TINYMCE_ANNOTATION_CLASSES_ATTRIBUTE,
		TINYMCE_ANNOTATION_ATTRIBUTES_ATTRIBUTE,
		PROOFREAD_HIT_ATTRIBUTE,
	].forEach((attribute) => node.removeAttribute(attribute));
	if (!node.className) node.removeAttribute('class');
};

const normalizeProofreadAnnotationsForUndo = (doc: Document, html: string) => {
	if (!html.includes(TINYMCE_ANNOTATION_ATTRIBUTE)) return html;

	const template = doc.createElement('template');
	template.innerHTML = html;
	const annotationNodes = Array.from(
		template.content.querySelectorAll<HTMLElement>(`[${TINYMCE_ANNOTATION_ATTRIBUTE}="${PROOFREAD_ANNOTATION_TYPE}"]`)
	).reverse();
	if (!annotationNodes.length) return html;

	annotationNodes.forEach((node) => {
		if (node.tagName === 'SPAN') {
			// TinyMCE creates its undo bookmark after BeforeAddUndo. Keeping the wrapper
			// preserves the live DOM path, while data-mce-bogus makes undo equality ignore it.
			node.setAttribute(TINYMCE_BOGUS_ATTRIBUTE, '1');
			node.removeAttribute(TINYMCE_ACTIVE_ANNOTATION_ATTRIBUTE);
			return;
		}

		removeProofreadAnnotationMetadata(node);
	});

	return template.innerHTML;
};

const stripProofreadAnnotationsForComparison = (doc: Document, html: string) => {
	if (!html.includes(TINYMCE_ANNOTATION_ATTRIBUTE)) return html;

	const template = doc.createElement('template');
	template.innerHTML = html;
	const annotationNodes = Array.from(
		template.content.querySelectorAll<HTMLElement>(`[${TINYMCE_ANNOTATION_ATTRIBUTE}="${PROOFREAD_ANNOTATION_TYPE}"]`)
	).reverse();
	if (!annotationNodes.length) return html;

	annotationNodes.forEach((node) => {
		if (node.tagName === 'SPAN') {
			node.replaceWith(...Array.from(node.childNodes));
		} else {
			removeProofreadAnnotationMetadata(node);
		}
	});
	return template.innerHTML;
};

const getUndoLevelHtml = (level: MutableUndoLevel) => (level.type === 'fragmented' ? (level.fragments ?? []).join('') : level.content);

const hasSameContentWithoutProofread = (doc: Document, left: MutableUndoLevel, right: MutableUndoLevel) =>
	stripProofreadAnnotationsForComparison(doc, getUndoLevelHtml(left)) === stripProofreadAnnotationsForComparison(doc, getUndoLevelHtml(right));

const copyUndoLevelContent = (source: MutableUndoLevel, target: MutableUndoLevel) => {
	target.type = source.type;
	target.content = source.content;
	target.fragments = source.fragments ? [...source.fragments] : null;
};

const getNormalizedNodeIndex = (node: Node) => {
	let index = 0;
	let currentType = node.nodeType;
	for (let sibling = node.previousSibling; sibling; sibling = sibling.previousSibling) {
		const siblingType = sibling.nodeType;
		if (siblingType !== TEXT_NODE || (siblingType !== currentType && (sibling as Text).data.length > 0)) {
			index += 1;
			currentType = siblingType;
		}
	}
	return index;
};

const getNormalizedChild = (parent: Node, targetIndex: number) => {
	let index = -1;
	let previousWasText = false;
	for (const child of Array.from(parent.childNodes)) {
		const isText = child.nodeType === TEXT_NODE;
		if (!isText || !previousWasText) index += 1;
		if (index === targetIndex) return child;
		previousWasText = isText;
	}
	return null;
};

const getRawBoundaryOffset = (container: Node, normalizedOffset: number) => {
	const children = Array.from(container.childNodes);
	for (let index = 0; index < children.length; index += 1) {
		if (getNormalizedNodeIndex(children[index]) >= normalizedOffset) return index;
	}
	return children.length;
};

const getNormalizedBoundaryOffset = (container: Node, rawOffset: number) => {
	const children = Array.from(container.childNodes);
	if (!children.length || rawOffset <= 0) return 0;
	if (rawOffset < children.length) return getNormalizedNodeIndex(children[rawOffset]);
	return getNormalizedNodeIndex(children[children.length - 1]) + 1;
};

const resolveBookmarkPath = (root: Node, path: readonly number[]): DomPoint | null => {
	if (!path.length || path.some((part) => !Number.isInteger(part) || part < 0)) return null;
	let container = root;
	for (let index = path.length - 1; index >= 1; index -= 1) {
		const child = getNormalizedChild(container, path[index]);
		if (!child) return null;
		container = child;
	}

	let offset = path[0];
	if (container.nodeType === TEXT_NODE) {
		let textNode = container as Text;
		while (offset > textNode.data.length && textNode.nextSibling?.nodeType === TEXT_NODE) {
			offset -= textNode.data.length;
			textNode = textNode.nextSibling as Text;
		}
		return { container: textNode, offset: Math.min(offset, textNode.data.length) };
	}
	return { container, offset: getRawBoundaryOffset(container, offset) };
};

const createBookmarkPath = (root: Node, point: DomPoint) => {
	const path = [point.container.nodeType === TEXT_NODE ? point.offset : getNormalizedBoundaryOffset(point.container, point.offset)];
	for (let node: Node | null = point.container; node && node !== root; node = node.parentNode) {
		path.push(getNormalizedNodeIndex(node));
		if (node.parentNode === root) return path;
	}
	return point.container === root ? path : null;
};

const BLOCK_SELECTOR =
	'address,article,aside,blockquote,div,dl,fieldset,figure,footer,form,h1,h2,h3,h4,h5,h6,header,li,nav,ol,p,pre,section,table,ul';

const findBlockAncestor = (node: Node, root: Node) => {
	for (let current: Node | null = node.nodeType === 1 ? node : node.parentNode; current && current !== root; current = current.parentNode) {
		if (current.nodeType === 1 && (current as Element).matches(BLOCK_SELECTOR)) return current as Element;
	}
	return null;
};

const findCorrespondingTargetScope = (sourceRoot: ParentNode, targetRoot: ParentNode, sourcePoint: DomPoint) => {
	const sourceBlock = findBlockAncestor(sourcePoint.container, sourceRoot as Node);
	if (!sourceBlock) return { sourceScope: sourceRoot as Node, targetScope: targetRoot as Node };

	const blockId = sourceBlock.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE);
	if (blockId) {
		const targetBlock = Array.from(targetRoot.querySelectorAll<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`)).find(
			(block) => block.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE) === blockId
		);
		if (targetBlock) return { sourceScope: sourceBlock, targetScope: targetBlock };
	}

	const sourceBlocks = Array.from(sourceRoot.querySelectorAll(BLOCK_SELECTOR));
	const blockIndex = sourceBlocks.indexOf(sourceBlock);
	const targetBlock = blockIndex >= 0 ? targetRoot.querySelectorAll(BLOCK_SELECTOR)[blockIndex] : null;
	return targetBlock ? { sourceScope: sourceBlock, targetScope: targetBlock } : { sourceScope: sourceRoot as Node, targetScope: targetRoot as Node };
};

const getTextOffset = (doc: Document, scope: Node, point: DomPoint) => {
	try {
		const range = doc.createRange();
		range.setStart(scope, 0);
		range.setEnd(point.container, point.offset);
		return range.toString().length;
	} catch {
		return null;
	}
};

const isProofreadWrapper = (node: Element) =>
	node.tagName === 'SPAN' && node.getAttribute(TINYMCE_ANNOTATION_ATTRIBUTE) === PROOFREAD_ANNOTATION_TYPE;

const findCorrespondingStableElement = (sourceScope: ParentNode, targetScope: ParentNode, sourceElement: Element) => {
	if (isProofreadWrapper(sourceElement)) return null;
	const tagName = sourceElement.tagName;
	const sourceElements = Array.from(sourceScope.querySelectorAll(tagName)).filter((node) => !isProofreadWrapper(node));
	const sourceIndex = sourceElements.indexOf(sourceElement);
	if (sourceIndex < 0) return null;
	return Array.from(targetScope.querySelectorAll(tagName)).filter((node) => !isProofreadWrapper(node))[sourceIndex] ?? null;
};

const remapElementBoundary = (sourceScope: ParentNode, targetScope: ParentNode, sourcePoint: DomPoint): DomPoint | null => {
	const children = Array.from(sourcePoint.container.childNodes);
	const right = children[sourcePoint.offset];
	if (right?.nodeType === 1) {
		const targetRight = findCorrespondingStableElement(sourceScope, targetScope, right as Element);
		if (targetRight?.parentNode) {
			return { container: targetRight.parentNode, offset: Array.from(targetRight.parentNode.childNodes).indexOf(targetRight) };
		}
	}

	const left = children[sourcePoint.offset - 1];
	if (left?.nodeType === 1) {
		const targetLeft = findCorrespondingStableElement(sourceScope, targetScope, left as Element);
		if (targetLeft?.parentNode) {
			return { container: targetLeft.parentNode, offset: Array.from(targetLeft.parentNode.childNodes).indexOf(targetLeft) + 1 };
		}
	}
	return null;
};

const resolveTextOffset = (doc: Document, scope: Node, targetOffset: number, affinity: 'backward' | 'forward'): DomPoint | null => {
	const walker = doc.createTreeWalker(scope, doc.defaultView?.NodeFilter?.SHOW_TEXT ?? SHOW_TEXT);
	let consumed = 0;
	let lastTextNode: Text | null = null;
	while (walker.nextNode()) {
		const textNode = walker.currentNode as Text;
		const end = consumed + textNode.data.length;
		if (targetOffset < end) return { container: textNode, offset: targetOffset - consumed };
		if (targetOffset === end) {
			if (affinity === 'backward') return { container: textNode, offset: textNode.data.length };
			const nextTextNode = walker.nextNode() as Text | null;
			return nextTextNode ? { container: nextTextNode, offset: 0 } : { container: textNode, offset: textNode.data.length };
		}
		consumed = end;
		lastTextNode = textNode;
	}
	return lastTextNode && targetOffset >= consumed ? { container: lastTextNode, offset: lastTextNode.data.length } : null;
};

const remapBookmarkPath = (doc: Document, sourceRoot: DocumentFragment, targetRoot: DocumentFragment, path: readonly number[]) => {
	const sourcePoint = resolveBookmarkPath(sourceRoot, path);
	if (!sourcePoint) return null;
	const { sourceScope, targetScope } = findCorrespondingTargetScope(sourceRoot, targetRoot, sourcePoint);
	if (sourcePoint.container.nodeType !== TEXT_NODE) {
		const targetPoint = remapElementBoundary(sourceScope as ParentNode, targetScope as ParentNode, sourcePoint);
		if (targetPoint) return createBookmarkPath(targetRoot, targetPoint);

		const children = Array.from(sourcePoint.container.childNodes);
		const right = children[sourcePoint.offset];
		const left = children[sourcePoint.offset - 1];
		const affinity =
			sourcePoint.offset === 0 || right?.nodeType === TEXT_NODE
				? 'forward'
				: sourcePoint.offset === children.length || left?.nodeType === TEXT_NODE
				? 'backward'
				: null;
		if (!affinity) return null;
		const textOffset = getTextOffset(doc, sourceScope, sourcePoint);
		if (textOffset === null) return null;
		const textPoint = resolveTextOffset(doc, targetScope, textOffset, affinity);
		return textPoint ? createBookmarkPath(targetRoot, textPoint) : null;
	}
	const textOffset = getTextOffset(doc, sourceScope, sourcePoint);
	if (textOffset === null) return null;
	const sourceTextNode = sourcePoint.container as Text;
	const affinity = sourcePoint.offset === sourceTextNode.data.length && sourcePoint.offset > 0 ? 'backward' : 'forward';
	const targetPoint = resolveTextOffset(doc, targetScope, textOffset, affinity);
	return targetPoint ? createBookmarkPath(targetRoot, targetPoint) : null;
};

const isPathBookmark = (bookmark: Bookmark | null | undefined): bookmark is PathBookmark =>
	bookmark !== null && bookmark !== undefined && 'start' in bookmark && Array.isArray(bookmark.start);

const remapUndoBookmark = (doc: Document, source: MutableUndoLevel, target: MutableUndoLevel) => {
	const bookmark = source.bookmark;
	if (!bookmark || getUndoLevelHtml(source) === getUndoLevelHtml(target) || !isPathBookmark(bookmark)) return bookmark;

	const sourceTemplate = doc.createElement('template');
	sourceTemplate.innerHTML = getUndoLevelHtml(source);
	const targetTemplate = doc.createElement('template');
	targetTemplate.innerHTML = getUndoLevelHtml(target);
	const start = remapBookmarkPath(doc, sourceTemplate.content, targetTemplate.content, bookmark.start);
	if (!start) return null;
	const end = bookmark.end ? remapBookmarkPath(doc, sourceTemplate.content, targetTemplate.content, bookmark.end) : undefined;
	if (bookmark.end && !end) return null;
	return { ...bookmark, start, ...(end ? { end } : {}) };
};

export const useProofreadAnnotations = (): ProofreadAnnotationsApi => {
	let editor: TinyMceEditor | null = null;
	let activeHitId: string | null = null;
	let activeHitListener: ActiveHitListener | null = null;
	let manualHitListener: ManualHitListener | null = null;
	let anchorUpdateListener: AnchorUpdateListener | null = null;
	let suppressAnnotationEvents = false;
	let suppressManualValidation = false;
	let manualCheckScheduled = false;
	let renderVersion = 0;
	const hitsById = new Map<string, AnnotationHit>();
	const desiredHitsById = new Map<string, AnnotationHit>();
	const registeredEditors = new WeakSet<TinyMceEditor>();
	const manuallyNotifiedAt = new Map<string, number>();
	const validBeforeInputIds = new Set<string>();

	const runWithoutUndo = (targetEditor: TinyMceEditor, task: () => void) => {
		targetEditor.undoManager.ignore(task);
	};

	const normalizeProofreadAnnotationsInUndoLevel = (event: BeforeAddUndoEvent) => {
		if (!editor) return;
		const doc = editor.getDoc();
		if (!doc) return;
		if (event.level.type === 'complete') {
			event.level.content = normalizeProofreadAnnotationsForUndo(doc, event.level.content);
		} else if (event.level.fragments) {
			event.level.fragments = event.level.fragments.map((fragment) => normalizeProofreadAnnotationsForUndo(doc, fragment));
		}
		if (event.lastLevel && hasSameContentWithoutProofread(doc, event.level, event.lastLevel)) {
			const remappedBookmark = remapUndoBookmark(doc, event.lastLevel, event.level);
			if (event.lastLevel.bookmark && !remappedBookmark) return;
			copyUndoLevelContent(event.level, event.lastLevel);
			if (remappedBookmark) event.lastLevel.bookmark = remappedBookmark;
		}
	};

	const restoreProofreadAnnotationsFromUndo = (targetEditor: TinyMceEditor) => {
		const body = targetEditor.getBody();
		if (!body) return;
		body
			.querySelectorAll<HTMLElement>(`[${TINYMCE_ANNOTATION_ATTRIBUTE}="${PROOFREAD_ANNOTATION_TYPE}"][${TINYMCE_BOGUS_ATTRIBUTE}]`)
			.forEach((node) => node.removeAttribute(TINYMCE_BOGUS_ATTRIBUTE));
	};

	const getCleanHtml = () => {
		if (!editor) return '';
		const html = editor.getContent();
		const doc = editor.getDoc();
		return doc ? stripProofreadAnnotationsForComparison(doc, html).trim() : html.trim();
	};

	const restoreAfterHistory = () => {
		if (editor) runWithoutUndo(editor, () => restoreProofreadAnnotationsFromUndo(editor as TinyMceEditor));
	};

	const normalizeAnnotationNodes = (nodes: readonly Element[], targetEditor: TinyMceEditor) => {
		const doc = targetEditor.getDoc();
		return sortElementsInDocumentOrder(
			nodes.filter((node) => node.nodeType === 1 && node.ownerDocument === doc && doc?.documentElement.contains(node))
		);
	};

	const getAnnotationNodes = (hitId: string, targetEditor = editor) => {
		if (!targetEditor) return [];
		const all = targetEditor.annotator.getAll(PROOFREAD_ANNOTATION_TYPE);
		return normalizeAnnotationNodes(all[hitId] ?? [], targetEditor);
	};

	const createAnnotationRangeFromNodes = (nodes: readonly Element[], targetEditor: TinyMceEditor) => {
		const doc = targetEditor.getDoc();
		if (!nodes.length || !doc) return null;
		try {
			const first = nodes[0];
			const last = nodes[nodes.length - 1];
			const range = doc.createRange();
			range.setStart(first, 0);
			range.setEnd(last, last.childNodes.length);
			return range.collapsed ? null : range;
		} catch {
			return null;
		}
	};

	const createAnnotationRange = (hitId: string, targetEditor = editor) => {
		if (!targetEditor) return null;
		return createAnnotationRangeFromNodes(getAnnotationNodes(hitId, targetEditor), targetEditor);
	};

	const collectMatchingHitIds = (targetEditor: TinyMceEditor, hits: readonly AnnotationHit[]) => {
		const matchingIds = new Set<string>();
		const all = targetEditor.annotator.getAll(PROOFREAD_ANNOTATION_TYPE);
		hits.forEach((hit) => {
			const nodes = normalizeAnnotationNodes(all[hit.id] ?? [], targetEditor);
			const range = createAnnotationRangeFromNodes(nodes, targetEditor);
			if (range?.toString() === hit.text) matchingIds.add(hit.id);
		});
		return matchingIds;
	};

	const syncCurrentAnchors = (targetEditor: TinyMceEditor, hits: readonly AnnotationHit[]) => {
		const updates = uniqueHits(hits).flatMap((hit) => {
			if (!isPendingHit(hit)) return [];
			const range = createAnnotationRange(hit.id, targetEditor);
			if (!range || range.toString() !== hit.text) return [];
			const anchor = getBlockLocalAnchorFromRange(range);
			if (!anchor || anchor.blockId !== hit.blockId) {
				notifyManualHit(hit.id);
				return [];
			}
			if (anchor.startOffset === hit.startOffset && anchor.endOffset === hit.endOffset) return [];
			return [{ id: hit.id, startOffset: anchor.startOffset, endOffset: anchor.endOffset }];
		});
		if (updates.length) anchorUpdateListener?.(updates);
	};

	const clearActiveVisual = (targetEditor: TinyMceEditor) => {
		Object.values(targetEditor.annotator.getAll(PROOFREAD_ANNOTATION_TYPE))
			.flat()
			.forEach((node) => {
				node.removeAttribute(TINYMCE_ACTIVE_ANNOTATION_ATTRIBUTE);
			});
	};

	const setActiveVisual = (targetEditor: TinyMceEditor, hitId: string | null, nodes: readonly Element[] = []) => {
		clearActiveVisual(targetEditor);
		if (!hitId) return;
		nodes.forEach((node) => {
			node.setAttribute(TINYMCE_ACTIVE_ANNOTATION_ATTRIBUTE, 'true');
		});
	};

	const updateActiveHit = (hitId: string | null, forceNotify = false) => {
		const changed = activeHitId !== hitId;
		activeHitId = hitId;
		if (changed || forceNotify) activeHitListener?.(hitId);
	};

	const notifyManualHit = (hitId: string) => {
		if (manuallyNotifiedAt.get(hitId) === renderVersion) return;
		manuallyNotifiedAt.set(hitId, renderVersion);
		manualHitListener?.(hitId);
	};

	const getAnnotationText = (hitId: string) => createAnnotationRange(hitId)?.toString() ?? null;

	const validate = (hit: AnnotationHit): AnnotationValidation => {
		if (!editor) {
			return { valid: false, expectedText: hit.text, actualText: null, reason: 'NOT_ATTACHED' };
		}
		const actualText = getAnnotationText(hit.id);
		if (actualText === null) {
			return { valid: false, expectedText: hit.text, actualText, reason: 'ANNOTATION_MISSING' };
		}
		if (actualText !== hit.text) {
			return { valid: false, expectedText: hit.text, actualText, reason: 'TEXT_CHANGED' };
		}
		return { valid: true, expectedText: hit.text, actualText, reason: 'MATCH' };
	};

	const captureBeforeManualInput = (event: { inputType?: string }) => {
		validBeforeInputIds.clear();
		if (!editor || suppressManualValidation || !/^(insert|delete)/i.test(event.inputType ?? '')) return;
		collectMatchingHitIds(editor, Array.from(hitsById.values())).forEach((hitId) => validBeforeInputIds.add(hitId));
	};

	const scheduleManualValidation = (event: { inputType?: string }) => {
		const targetEditor = editor;
		if (
			!targetEditor ||
			suppressManualValidation ||
			manualCheckScheduled ||
			(event.inputType !== undefined && !/^(insert|delete)/i.test(event.inputType))
		)
			return;
		const candidateIds = Array.from(validBeforeInputIds);
		validBeforeInputIds.clear();
		if (!candidateIds.length) return;
		manualCheckScheduled = true;
		queueMicrotask(() => {
			manualCheckScheduled = false;
			if (editor !== targetEditor || suppressManualValidation) return;
			const candidateHits = candidateIds.map((hitId) => hitsById.get(hitId)).filter((hit): hit is AnnotationHit => hit !== undefined);
			const validAfterInput = collectMatchingHitIds(targetEditor, candidateHits);
			syncCurrentAnchors(
				targetEditor,
				candidateHits.filter((hit) => validAfterInput.has(hit.id))
			);
			candidateIds.forEach((hitId) => {
				if (!validAfterInput.has(hitId)) notifyManualHit(hitId);
			});
		});
	};

	const clearInternal = (targetEditor: TinyMceEditor) => {
		restoreProofreadAnnotationsFromUndo(targetEditor);
		clearActiveVisual(targetEditor);
		targetEditor.annotator.removeAll(PROOFREAD_ANNOTATION_TYPE);
	};

	const removeAnnotations = (targetEditor: TinyMceEditor, hitIds: readonly string[]) => {
		hitIds.forEach((hitId) => {
			const nodes = getAnnotationNodes(hitId, targetEditor);
			const range = createAnnotationRange(hitId, targetEditor);
			if (!nodes.length) return;
			try {
				if (range) targetEditor.selection.setRng(range);
				else targetEditor.selection.select(nodes[0]);
				targetEditor.annotator.remove(PROOFREAD_ANNOTATION_TYPE);
			} catch {
				/* an overlapping annotation may already have removed these nodes */
			}
		});
	};

	const clear = () => {
		// TinyMCE may already have removed the previous instance before a replacement editor attaches.
		if (editor && !editor.removed && !editor.destroyed && editor.getBody()) {
			runWithoutUndo(editor, () => clearInternal(editor as TinyMceEditor));
		}
		hitsById.clear();
		desiredHitsById.clear();
		renderVersion += 1;
		updateActiveHit(null);
	};

	const attach = (
		targetEditor: TinyMceEditor,
		onActiveHit: ActiveHitListener,
		onManualHit?: ManualHitListener,
		onAnchorUpdates?: AnchorUpdateListener
	) => {
		if (editor && editor !== targetEditor) detach();
		editor = targetEditor;
		activeHitListener = onActiveHit;
		manualHitListener = onManualHit ?? null;
		anchorUpdateListener = onAnchorUpdates ?? null;

		if (!registeredEditors.has(targetEditor)) {
			targetEditor.annotator.register(PROOFREAD_ANNOTATION_TYPE, {
				persistent: false,
				decorate: (uid) => ({
					classes: [PROOFREAD_ANNOTATION_CLASS],
					attributes: {
						[PROOFREAD_HIT_ATTRIBUTE]: uid,
					},
				}),
			});
			targetEditor.annotator.annotationChanged(PROOFREAD_ANNOTATION_TYPE, (state, _name, detail) => {
				if (editor !== targetEditor || suppressAnnotationEvents) return;
				if (!state || !detail?.uid) {
					runWithoutUndo(targetEditor, () => setActiveVisual(targetEditor, null));
					updateActiveHit(null);
					return;
				}
				const nodes = (detail.nodes ?? []).filter((node): node is Element => node?.nodeType === 1);
				runWithoutUndo(targetEditor, () => setActiveVisual(targetEditor, detail.uid, nodes));
				updateActiveHit(detail.uid, true);
			});
			registeredEditors.add(targetEditor);
		}

		targetEditor.off('input', scheduleManualValidation);
		targetEditor.off('beforeinput', captureBeforeManualInput);
		targetEditor.off('BeforeAddUndo', normalizeProofreadAnnotationsInUndoLevel);
		targetEditor.on('beforeinput', captureBeforeManualInput);
		targetEditor.on('input', scheduleManualValidation);
		targetEditor.on('BeforeAddUndo', normalizeProofreadAnnotationsInUndoLevel);
	};

	const getBlockOrderMap = (targetEditor: TinyMceEditor) => {
		const order = new Map<string, number>();
		const body = targetEditor.getBody();
		if (!body) return order;
		if (body.hasAttribute(PROOFREAD_BLOCK_ATTRIBUTE)) {
			const bodyId = body.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE);
			if (bodyId) order.set(bodyId, 0);
		}
		let nextOrder = order.size;
		Array.from(body.querySelectorAll<HTMLElement>(`[${PROOFREAD_BLOCK_ATTRIBUTE}]`)).forEach((block) => {
			const blockId = block.getAttribute(PROOFREAD_BLOCK_ATTRIBUTE);
			if (blockId && !order.has(blockId)) {
				order.set(blockId, nextOrder);
				nextOrder += 1;
			}
		});
		return order;
	};

	const render = (hits: readonly AnnotationHit[]) => {
		if (!editor) return [];
		const targetEditor = editor;
		const previouslyActiveHitId = activeHitId;
		const blockOrder = getBlockOrderMap(targetEditor);
		const candidates = uniqueHits(hits)
			.filter(isRenderableHit)
			.filter((hit) => getHitSpan(hit) !== null)
			.sort((left, right) => {
				const leftOrder = isValidOffset(left.blockOrder) ? left.blockOrder : blockOrder.get(left.blockId ?? '') ?? -1;
				const rightOrder = isValidOffset(right.blockOrder) ? right.blockOrder : blockOrder.get(right.blockId ?? '') ?? -1;
				return rightOrder - leftOrder || (right.startOffset ?? -1) - (left.startOffset ?? -1) || right.id.localeCompare(left.id);
			});
		desiredHitsById.clear();
		candidates.forEach((hit) => desiredHitsById.set(hit.id, hit));
		const renderedIds = new Set<string>();
		const candidateIds = new Set(candidates.map((hit) => hit.id));
		const obsoleteIds = Array.from(hitsById.keys()).filter((hitId) => {
			const nextHit = candidates.find((hit) => hit.id === hitId);
			return !nextHit || !hasSameAnchor(hitsById.get(hitId), nextHit);
		});
		Object.keys(targetEditor.annotator.getAll(PROOFREAD_ANNOTATION_TYPE)).forEach((hitId) => {
			if (!candidateIds.has(hitId) && !obsoleteIds.includes(hitId)) obsoleteIds.push(hitId);
		});
		let bookmark: Bookmark | null = null;
		try {
			bookmark = targetEditor.selection.getBookmark(2, true);
		} catch {
			bookmark = null;
		}

		suppressAnnotationEvents = true;
		try {
			runWithoutUndo(targetEditor, () => {
				removeAnnotations(targetEditor, obsoleteIds);
				candidates.forEach((hit) => {
					if (hasSameAnchor(hitsById.get(hit.id), hit) && getAnnotationNodes(hit.id, targetEditor).length) {
						renderedIds.add(hit.id);
						return;
					}
					const range = createBlockLocalRange(targetEditor, hit);
					if (!range || range.toString() !== hit.text) return;
					const doc = targetEditor.getDoc();
					const block = getBlockElement(targetEditor, hit.blockId!);
					if (!doc || !block) return;
					// 跨已有批注整体 annotate 会移动被包含的节点。逐文本节点装饰，保留重叠命中及正文顺序。
					const segments = collectTextNodes(doc, block)
						.filter((node) => range.intersectsNode(node))
						.map((node) => ({
							node,
							start: node === range.startContainer ? range.startOffset : 0,
							end: node === range.endContainer ? range.endOffset : node.data.length,
						}))
						.filter(({ start, end }) => start < end);
					segments.reverse().forEach(({ node, start, end }) => {
						const segment = doc.createRange();
						segment.setStart(node, start);
						segment.setEnd(node, end);
						const marker = doc.createElement('span');
						marker.classList.add(TINYMCE_ANNOTATION_CLASS, PROOFREAD_ANNOTATION_CLASS);
						marker.setAttribute(TINYMCE_ANNOTATION_ATTRIBUTE, PROOFREAD_ANNOTATION_TYPE);
						marker.setAttribute(TINYMCE_ANNOTATION_UID_ATTRIBUTE, hit.id);
						marker.setAttribute(PROOFREAD_HIT_ATTRIBUTE, hit.id);
						segment.surroundContents(marker);
					});
					renderedIds.add(hit.id);
				});
				if (bookmark) {
					try {
						targetEditor.selection.moveToBookmark(bookmark);
					} catch {
						/* selection may belong to replaced editor content */
					}
				}
			});
		} finally {
			suppressAnnotationEvents = false;
		}

		hitsById.clear();
		candidates.forEach((hit) => {
			if (renderedIds.has(hit.id)) hitsById.set(hit.id, hit);
		});
		renderVersion += 1;
		if (previouslyActiveHitId && renderedIds.has(previouslyActiveHitId)) {
			runWithoutUndo(targetEditor, () =>
				setActiveVisual(targetEditor, previouslyActiveHitId, getAnnotationNodes(previouslyActiveHitId, targetEditor))
			);
		} else {
			updateActiveHit(null);
		}
		return uniqueHits(hits)
			.map((hit) => hit.id)
			.filter((hitId) => renderedIds.has(hitId));
	};

	const activate = (hitId: string) => {
		if (!editor) return false;
		const targetEditor = editor;
		const nodes = getAnnotationNodes(hitId, targetEditor);
		const range = createAnnotationRange(hitId, targetEditor);
		if (!nodes.length || !range) return false;

		suppressAnnotationEvents = true;
		try {
			runWithoutUndo(targetEditor, () => {
				setActiveVisual(targetEditor, hitId, nodes);
				targetEditor.selection.setRng(range);
			});
			targetEditor.focus();
			const firstNode = nodes[0] as HTMLElement;
			firstNode.scrollIntoView({ block: 'center', behavior: 'smooth' });
			targetEditor.nodeChanged();
		} finally {
			suppressAnnotationEvents = false;
		}
		updateActiveHit(hitId, true);
		return true;
	};

	const compareApplications = (left: ResolvedApplication, right: ResolvedApplication) => {
		const domOrder = compareNodes(left.firstNode, right.firstNode);
		if (domOrder !== 0) return domOrder;
		const leftOrder = left.hit.blockOrder ?? -1;
		const rightOrder = right.hit.blockOrder ?? -1;
		return leftOrder - rightOrder || (left.hit.startOffset ?? -1) - (right.hit.startOffset ?? -1) || left.hit.id.localeCompare(right.hit.id);
	};

	const applyMany = (
		targetHits: readonly AnnotationHit[],
		replacement: AnnotationReplacementResolver,
		allPendingHits: readonly AnnotationHit[]
	): AnnotationApplyResult => {
		if (!editor) return { appliedIds: [], affectedIds: [], invalidIds: [], anchorUpdates: [] };
		const targetEditor = editor;
		const invalidIdSet = new Set<string>();
		const resolved = uniqueHits(targetHits)
			.filter(isPendingHit)
			.map((hit): ResolvedApplication | null => {
				const validation = validate(hit);
				if (!validation.valid) {
					invalidIdSet.add(hit.id);
					return null;
				}
				const nextText = typeof replacement === 'function' ? replacement(hit) : replacement;
				if (nextText === null || nextText === undefined) return null;
				const nodes = getAnnotationNodes(hit.id, targetEditor);
				const range = createAnnotationRange(hit.id, targetEditor);
				if (!nodes.length || !range) {
					invalidIdSet.add(hit.id);
					return null;
				}
				return { hit, range, replacement: nextText, firstNode: nodes[0] };
			})
			.filter((item): item is ResolvedApplication => item !== null)
			.sort(compareApplications);

		const nonOverlapping: ResolvedApplication[] = [];
		resolved.forEach((candidate) => {
			if (!nonOverlapping.some((accepted) => hitsOverlap(candidate.hit, accepted.hit))) nonOverlapping.push(candidate);
		});
		if (!nonOverlapping.length) return { appliedIds: [], affectedIds: [], invalidIds: [...invalidIdSet], anchorUpdates: [] };

		const appliedIdSet = new Set<string>();
		const previousAnnotationSuppression = suppressAnnotationEvents;
		const previousManualSuppression = suppressManualValidation;
		suppressAnnotationEvents = true;
		suppressManualValidation = true;
		try {
			// Synchronize the current level's wrapper shape before beforeChange captures
			// a bookmark, without adding a decoration-only undo level.
			targetEditor.undoManager.add();
			targetEditor.undoManager.transact(() => {
				[...nonOverlapping]
					.sort((left, right) => compareApplications(right, left))
					.forEach((application) => {
						try {
							targetEditor.selection.setRng(application.range);
							targetEditor.selection.setContent(escapePlainText(application.replacement));
							appliedIdSet.add(application.hit.id);
						} catch {
							invalidIdSet.add(application.hit.id);
						}
					});
				targetEditor.nodeChanged();
			});

			const appliedHits = nonOverlapping.filter((application) => appliedIdSet.has(application.hit.id)).map((application) => application.hit);
			const appliedEdits = nonOverlapping
				.filter((application) => appliedIdSet.has(application.hit.id))
				.map((application) => ({ hit: application.hit, replacement: application.replacement }));
			const affectedIds = uniqueHits([...allPendingHits, ...targetHits])
				.filter(isPendingHit)
				.filter((hit) => !appliedIdSet.has(hit.id) && appliedHits.some((appliedHit) => hitsOverlap(hit, appliedHit)))
				.map((hit) => hit.id);
			const removedIds = [...appliedIdSet, ...affectedIds];
			runWithoutUndo(targetEditor, () => removeAnnotations(targetEditor, removedIds));
			removedIds.forEach((hitId) => hitsById.delete(hitId));
			removedIds.forEach((hitId) => desiredHitsById.delete(hitId));
			if (activeHitId && removedIds.includes(activeHitId)) {
				runWithoutUndo(targetEditor, () => setActiveVisual(targetEditor, null));
				updateActiveHit(null);
			}
			return {
				appliedIds: uniqueHits(targetHits)
					.map((hit) => hit.id)
					.filter((hitId) => appliedIdSet.has(hitId)),
				affectedIds,
				invalidIds: [...invalidIdSet],
				anchorUpdates: rebasePendingHitAnchors(allPendingHits, appliedEdits),
			};
		} finally {
			suppressAnnotationEvents = previousAnnotationSuppression;
			suppressManualValidation = previousManualSuppression;
		}
	};

	const applyOne = (hit: AnnotationHit, replacement: string, allPendingHits: readonly AnnotationHit[]) =>
		applyMany([hit], replacement, allPendingHits);

	const detach = () => {
		const targetEditor = editor;
		if (targetEditor) {
			targetEditor.off('beforeinput', captureBeforeManualInput);
			targetEditor.off('input', scheduleManualValidation);
			targetEditor.off('BeforeAddUndo', normalizeProofreadAnnotationsInUndoLevel);
			clear();
		}
		editor = null;
		activeHitListener = null;
		manualHitListener = null;
		anchorUpdateListener = null;
		manualCheckScheduled = false;
		manuallyNotifiedAt.clear();
		validBeforeInputIds.clear();
	};

	return {
		attach,
		render,
		activate,
		clear,
		applyOne,
		applyMany,
		getAnnotationText,
		getCleanHtml,
		restoreAfterHistory,
		validate,
		detach,
	};
};
