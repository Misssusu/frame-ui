// @vitest-environment jsdom

import { describe, expect, it } from 'vitest';
import {
	getBlockLocalAnchorFromRange,
	recoverUnresolvedExactAnchors,
	type AnnotationHit,
} from './useProofreadAnnotations';

const unresolvedHit = (overrides: Partial<AnnotationHit> = {}): AnnotationHit => ({
	id: 'hit-1',
	blockId: 'block-1',
	text: '目标词',
	anchorStatus: 'UNRESOLVED',
	handleStatus: 'PENDING',
	...overrides,
});

describe('getBlockLocalAnchorFromRange', () => {
	it('reads the live block-local offsets after text before an annotation changes', () => {
		document.body.innerHTML = '<p data-proofread-block-id="block-1">甲<span>目标词</span>后文</p>';
		const block = document.querySelector('p') as HTMLParagraphElement;
		const target = document.querySelector('span') as HTMLSpanElement;
		(block.firstChild as Text).data = '新增甲';
		const range = document.createRange();
		range.selectNodeContents(target);

		expect(getBlockLocalAnchorFromRange(range)).toEqual({
			blockId: 'block-1',
			startOffset: 3,
			endOffset: 6,
		});
	});

	it('rejects a range that crosses proofreading blocks', () => {
		document.body.innerHTML =
			'<p data-proofread-block-id="block-1">第一段</p><p data-proofread-block-id="block-2">第二段</p>';
		const blocks = document.querySelectorAll('p');
		const range = document.createRange();
		range.setStart(blocks[0].firstChild as Text, 1);
		range.setEnd(blocks[1].firstChild as Text, 1);

		expect(getBlockLocalAnchorFromRange(range)).toBeNull();
	});
});

describe('recoverUnresolvedExactAnchors', () => {
	it('recovers a unique exact quote after the user edits text before it', () => {
		document.body.innerHTML = '<p data-proofread-block-id="block-1">新增前文目标词后文</p>';

		expect(recoverUnresolvedExactAnchors(document.body, [unresolvedHit()])).toEqual([
			{
				id: 'hit-1',
				blockId: 'block-1',
				blockOrder: 0,
				startOffset: '新增前文'.length,
				endOffset: '新增前文目标词'.length,
			},
		]);
	});

	it('ignores stale model context when the exact quote is unique in its block', () => {
		document.body.innerHTML = '<p data-proofread-block-id="block-1">签订时间：2026年7 月22日</p>';

		expect(
			recoverUnresolvedExactAnchors(document.body, [
				unresolvedHit({ text: '2026', contextBefore: '签订时间：', contextAfter: '年7月22日' }),
			]),
		).toEqual([
			{
				id: 'hit-1',
				blockId: 'block-1',
				blockOrder: 0,
				startOffset: '签订时间：'.length,
				endOffset: '签订时间：2026'.length,
			},
		]);
	});

	it('uses adjacent context only to disambiguate repeated exact quotes', () => {
		document.body.innerHTML = '<p data-proofread-block-id="block-1">甲错误乙，丙错误丁</p>';

		expect(
			recoverUnresolvedExactAnchors(document.body, [
				unresolvedHit({ text: '错误', contextBefore: '丙', contextAfter: '丁' }),
			]),
		).toEqual([
			{
				id: 'hit-1',
				blockId: 'block-1',
				blockOrder: 0,
				startOffset: '甲错误乙，丙'.length,
				endOffset: '甲错误乙，丙错误'.length,
			},
		]);
	});

	it('keeps wrong or ambiguous quotes unresolved', () => {
		document.body.innerHTML = '<p data-proofread-block-id="block-1">甲错误乙，丙错误丁</p>';

		expect(
			recoverUnresolvedExactAnchors(document.body, [
				unresolvedHit({ id: 'ambiguous', text: '错误', contextBefore: '不存在' }),
				unresolvedHit({ id: 'wrong', text: '甲方在收到甲方的付款后' }),
			]),
		).toEqual([]);
	});
});
