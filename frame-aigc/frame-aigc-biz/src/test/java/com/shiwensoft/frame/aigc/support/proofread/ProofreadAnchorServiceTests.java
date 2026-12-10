package com.shiwensoft.frame.aigc.support.proofread;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProofreadAnchorServiceTests {

	private final ProofreadAnchorService service = new ProofreadAnchorService();

	@Test
	void preparesModelInputWithStableBlockIdsAndPreservesExistingId() {
		String html = "<h1 data-proofread-block-id=\"kept-id\">标题</h1>"
				+ "<p>正文</p><table><tr><td>单元格</td></tr></table>";

		PreparedProofreadContent prepared = service.prepare(html);
		Document document = Jsoup.parse(prepared.normalizedHtml());
		Element heading = document.selectFirst("h1");
		Element paragraph = document.selectFirst("p");
		Element cell = document.selectFirst("td");

		assertThat(heading).isNotNull();
		assertThat(paragraph).isNotNull();
		assertThat(cell).isNotNull();
		assertThat(heading.attr(ProofreadAnchorService.BLOCK_ID_ATTRIBUTE)).isEqualTo("kept-id");
		assertThat(paragraph.attr(ProofreadAnchorService.BLOCK_ID_ATTRIBUTE)).isNotBlank();
		assertThat(cell.attr(ProofreadAnchorService.BLOCK_ID_ATTRIBUTE)).isNotBlank();
		assertThat(prepared.blocks()).extracting(ProofreadContentBlock::blockOrder).containsExactly(0, 1, 2);
		assertThat(prepared.modelInput()).isEqualTo(prepared.normalizedHtml());
		assertThat(service.prepare(prepared.normalizedHtml()).normalizedHtml()).isEqualTo(prepared.normalizedHtml());
	}

	@Test
	void resolvesUniqueQuoteWithinRequestedBlockUsingUtf16Offsets() {
		PreparedProofreadContent prepared = service.prepare("<p>😀前缀错误后缀</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "错误", null, null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.blockId()).isEqualTo(block.blockId());
		assertThat(resolution.blockOrder()).isZero();
		assertThat(resolution.startOffset()).isEqualTo("😀前缀".length());
		assertThat(resolution.endOffset()).isEqualTo("😀前缀错误".length());
		assertThat(resolution.reason()).isNull();
	}

	@Test
	void resolvesUniqueExactQuoteWithinRequestedBlockWhenModelContextHasWhitespaceDrift() {
		PreparedProofreadContent prepared = service.prepare("<p>签订时间：2026年7 月22日</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "2026", "签订时间：",
				"年7月22日");

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.startOffset()).isEqualTo("签订时间：".length());
		assertThat(resolution.endOffset()).isEqualTo("签订时间：2026".length());
	}

	@Test
	void resolvesUniqueExactQuoteWithinRequestedBlockWhenModelContextComesFromNeighbouringCell() {
		PreparedProofreadContent prepared = service.prepare("""
				<table><tr><td>银行账户</td><td>15417001040034493</td></tr></table>
				""");
		ProofreadContentBlock accountBlock = prepared.blocks().stream()
				.filter(block -> block.text().equals("15417001040034493"))
				.findFirst()
				.orElseThrow();

		ProofreadAnchorResolution resolution = service.resolve(prepared, accountBlock.blockId(),
				"15417001040034493", "银行账户", null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.startOffset()).isZero();
		assertThat(resolution.endOffset()).isEqualTo("15417001040034493".length());
	}

	@Test
	void keepsRepeatedQuoteUnresolvedWhenModelContextDoesNotDisambiguateIt() {
		PreparedProofreadContent prepared = service.prepare("<p>甲错误乙，丙错误丁</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "错误", "不存在", null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.UNRESOLVED);
		assertThat(resolution.startOffset()).isNull();
		assertThat(resolution.endOffset()).isNull();
	}

	@Test
	void calculatesOffsetsFromConcatenatedDomTextNodesAcrossInlineElements() {
		PreparedProofreadContent prepared = service.prepare("<p>前<strong>跨节点</strong>后</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "前跨节点后", null, null);

		assertThat(block.text()).isEqualTo("前跨节点后");
		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.startOffset()).isZero();
		assertThat(resolution.endOffset()).isEqualTo("前跨节点后".length());
	}

	@Test
	void usesAdjacentContextToDisambiguateRepeatedQuote() {
		PreparedProofreadContent prepared = service.prepare("<p>甲错误乙，丙错误丁</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "错误", "丙", "丁");

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.startOffset()).isEqualTo("甲错误乙，丙".length());
		assertThat(resolution.endOffset()).isEqualTo("甲错误乙，丙错误".length());
	}

	@Test
	void leavesRepeatedQuoteUnresolvedInsteadOfGuessing() {
		PreparedProofreadContent prepared = service.prepare("<p>甲错误乙，丙错误丁</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "错误", null, null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.UNRESOLVED);
		assertThat(resolution.reason()).isEqualTo(ProofreadAnchorUnresolvedReason.AMBIGUOUS_MATCH);
		assertThat(resolution.startOffset()).isNull();
		assertThat(resolution.endOffset()).isNull();
	}

	@Test
	void resolvesMissingBlockIdOnlyWhenMatchIsGloballyUnique() {
		PreparedProofreadContent prepared = service.prepare("<p>第一段唯一问题</p><p>第二段正常</p>");

		ProofreadAnchorResolution resolution = service.resolve(prepared, null, "唯一问题", "第一段", null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.blockId()).isEqualTo(prepared.blocks().get(0).blockId());
		assertThat(resolution.blockOrder()).isZero();
	}

	@Test
	void leavesMissingBlockIdUnresolvedWhenMatchIsNotGloballyUnique() {
		PreparedProofreadContent prepared = service.prepare("<p>第一段重复</p><p>第二段重复</p>");

		ProofreadAnchorResolution resolution = service.resolve(prepared, "", "重复", null, null);

		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.UNRESOLVED);
		assertThat(resolution.reason()).isEqualTo(ProofreadAnchorUnresolvedReason.AMBIGUOUS_MATCH);
	}

	@Test
	void leavesUnknownBlockAndMissingQuoteUnresolved() {
		PreparedProofreadContent prepared = service.prepare("<p>正文</p>");

		assertThat(service.resolve(prepared, "missing-block", "正文", null, null).reason())
				.isEqualTo(ProofreadAnchorUnresolvedReason.BLOCK_NOT_FOUND);
		assertThat(service.resolve(prepared, prepared.blocks().get(0).blockId(), "不存在", null, null).reason())
				.isEqualTo(ProofreadAnchorUnresolvedReason.NO_MATCH);
		assertThat(service.resolve(prepared, prepared.blocks().get(0).blockId(), "", null, null).reason())
				.isEqualTo(ProofreadAnchorUnresolvedReason.MISSING_QUOTE);
	}

	@Test
	void doesNotCountNestedContentBlockTwiceForGlobalFallback() {
		PreparedProofreadContent prepared = service.prepare("<blockquote><p>嵌套唯一问题</p></blockquote>");

		ProofreadAnchorResolution resolution = service.resolve(prepared, null, "唯一问题", "嵌套", null);

		assertThat(prepared.searchSegments()).hasSize(1);
		assertThat(prepared.searchSegments().get(0).blockOrder()).isEqualTo(1);
		assertThat(prepared.searchSegments().get(0).text()).isEqualTo("嵌套唯一问题");
		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.blockId()).isEqualTo(prepared.blocks().get(1).blockId());
	}

	@Test
	void resolvesParentDirectTextWithoutMatchingAcrossNestedBlockBoundary() {
		PreparedProofreadContent prepared = service.prepare("<blockquote>直属唯一<p>嵌套</p>末尾</blockquote>");
		ProofreadContentBlock parentBlock = prepared.blocks().get(0);

		ProofreadAnchorResolution directResolution = service.resolve(prepared, null, "直属唯一", null, null);
		ProofreadAnchorResolution tailResolution = service.resolve(prepared, null, "末尾", null, null);
		ProofreadAnchorResolution crossBoundaryResolution = service.resolve(prepared, null, "唯一嵌套", null, null);

		assertThat(prepared.searchSegments()).extracting(ProofreadSearchSegment::text)
				.containsExactly("直属唯一", "末尾", "嵌套");
		assertThat(directResolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(directResolution.blockId()).isEqualTo(parentBlock.blockId());
		assertThat(directResolution.startOffset()).isZero();
		assertThat(tailResolution.blockId()).isEqualTo(parentBlock.blockId());
		assertThat(tailResolution.startOffset()).isEqualTo("直属唯一嵌套".length());
		assertThat(crossBoundaryResolution.status()).isEqualTo(ProofreadAnchorStatus.UNRESOLVED);
		assertThat(crossBoundaryResolution.reason()).isEqualTo(ProofreadAnchorUnresolvedReason.NO_MATCH);
	}

	@Test
	void reassignsDuplicateExistingBlockIdsAndKeepsFirstOccurrenceStable() {
		PreparedProofreadContent prepared = service.prepare("<p data-proofread-block-id=\"duplicate\">甲</p>"
				+ "<p data-proofread-block-id=\"duplicate\">乙</p>");

		ProofreadAnchorResolution resolution = service.resolve(prepared, "duplicate", "甲", null, null);
		ProofreadAnchorResolution fallbackResolution = service.resolve(prepared, null, "甲", null, null);

		assertThat(prepared.blocks()).extracting(ProofreadContentBlock::blockId)
				.containsExactly("duplicate", "proofread-block-1")
				.doesNotHaveDuplicates();
		assertThat(service.prepare(prepared.normalizedHtml()).normalizedHtml()).isEqualTo(prepared.normalizedHtml());
		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(fallbackResolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
	}

	@Test
	void normalizesExistingBlockIdBeforeModelInputAndResolution() {
		PreparedProofreadContent prepared = service.prepare("<p data-proofread-block-id=\"  spaced  \">正文</p>");

		ProofreadAnchorResolution resolution = service.resolve(prepared, " spaced ", "正文", null, null);

		assertThat(prepared.blocks().get(0).blockId()).isEqualTo("spaced");
		assertThat(Jsoup.parse(prepared.modelInput()).selectFirst("p")
				.attr(ProofreadAnchorService.BLOCK_ID_ATTRIBUTE)).isEqualTo("spaced");
		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
	}

	@Test
	void wrapsBareTextAndInlineFragmentInAStableContentBlock() {
		PreparedProofreadContent prepared = service.prepare("纯文本<strong>强调</strong>");

		assertThat(prepared.blocks()).hasSize(1);
		assertThat(prepared.blocks().get(0).tagName()).isEqualTo("p");
		assertThat(prepared.blocks().get(0).text()).isEqualTo("纯文本强调");
		assertThat(service.resolve(prepared, null, "文本强调", "纯", null).status())
				.isEqualTo(ProofreadAnchorStatus.LOCATED);
	}

	@Test
	void keepsDomTextCoordinatesForBrAndHtmlEntities() {
		PreparedProofreadContent prepared = service.prepare("<p>A<br>B&amp;C&nbsp;D</p>");
		ProofreadContentBlock block = prepared.blocks().get(0);

		ProofreadAnchorResolution resolution = service.resolve(prepared, block.blockId(), "B&C", null, "\u00A0D");

		assertThat(block.text()).isEqualTo("AB&C\u00A0D");
		assertThat(resolution.status()).isEqualTo(ProofreadAnchorStatus.LOCATED);
		assertThat(resolution.startOffset()).isEqualTo(1);
		assertThat(resolution.endOffset()).isEqualTo(4);
	}

}
