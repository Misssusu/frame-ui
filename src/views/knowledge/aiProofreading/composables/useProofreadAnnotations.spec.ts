import { describe, expect, it } from 'vitest';
import { rebasePendingHitAnchors, type AnnotationHit } from './useProofreadAnnotations';

const hit = (id: string, blockId: string, startOffset: number, endOffset: number): AnnotationHit => ({
	id,
	blockId,
	startOffset,
	endOffset,
	text: id,
	anchorStatus: 'LOCATED',
	handleStatus: 'PENDING',
});

describe('rebasePendingHitAnchors', () => {
	it('moves later hits by the UTF-16 length delta of an earlier replacement', () => {
		const applied = hit('applied', 'block-1', 4, 7);
		const later = hit('later', 'block-1', 12, 16);

		expect(rebasePendingHitAnchors([applied, later], [{ hit: applied, replacement: '四个字符' }])).toEqual([
			{ id: 'later', startOffset: 13, endOffset: 17 },
		]);
	});

	it('supports deletion and accumulates multiple earlier replacements', () => {
		const first = hit('first', 'block-1', 1, 4);
		const second = hit('second', 'block-1', 6, 8);
		const later = hit('later', 'block-1', 12, 15);

		expect(
			rebasePendingHitAnchors(
				[first, second, later],
				[
					{ hit: first, replacement: '甲' },
					{ hit: second, replacement: '五个字符啊' },
				],
			),
		).toEqual([{ id: 'later', startOffset: 13, endOffset: 16 }]);
	});

	it('does not move overlapping, earlier, other-block, or same-length hits', () => {
		const applied = hit('applied', 'block-1', 4, 7);
		const overlapping = hit('overlapping', 'block-1', 6, 9);
		const earlier = hit('earlier', 'block-1', 0, 2);
		const otherBlock = hit('other-block', 'block-2', 12, 16);
		const later = hit('later', 'block-1', 12, 16);

		expect(
			rebasePendingHitAnchors(
				[applied, overlapping, earlier, otherBlock, later],
				[{ hit: applied, replacement: '三个字' }],
			),
		).toEqual([]);
	});
});
