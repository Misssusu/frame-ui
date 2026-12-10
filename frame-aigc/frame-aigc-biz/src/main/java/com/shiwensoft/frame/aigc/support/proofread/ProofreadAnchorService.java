package com.shiwensoft.frame.aigc.support.proofread;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 为审校正文分配稳定内容块标识，并确定性解析模型返回的文本锚点。
 * <p>
 * 本类不依赖 Spring。块内 offset 使用 Java/JavaScript 共同采用的 UTF-16 代码单元，坐标文本由目标元素下
 * 所有 DOM 文本节点按文档顺序直接拼接得到，不做空白折叠，也不为 {@code br} 合成字符。
 * </p>
 */
public final class ProofreadAnchorService {

	public static final String BLOCK_ID_ATTRIBUTE = "data-proofread-block-id";

	private static final String GENERATED_BLOCK_ID_PREFIX = "proofread-block-";

	private static final String CONTENT_BLOCK_SELECTOR = String.join(",", "p", "h1", "h2", "h3", "h4", "h5",
			"h6", "li", "dt", "dd", "td", "th", "blockquote", "pre", "address", "figcaption", "caption", "div",
			"section", "article");

	/**
	 * 规范化正文并为每个内容块保留或分配稳定标识。
	 * <p>
	 * 已有非空且唯一的标识去除首尾空白后保留。缺失或重复标识按文档顺序确定性生成，并避开所有已有标识；
	 * 将本方法的输出再次作为输入时，标识保持不变。
	 * </p>
	 * @param htmlContent 原始正文 HTML，可以是片段或完整 HTML
	 * @return 同时用于模型输入与结果解析的准备结果
	 */
	public PreparedProofreadContent prepare(String htmlContent) {
		Document document = Jsoup.parse(htmlContent == null ? "" : htmlContent);
		document.outputSettings(new Document.OutputSettings().prettyPrint(false));
		Element body = document.body();
		List<Element> elements = selectContentBlocks(body);
		Set<String> reservedBlockIds = collectReservedBlockIds(elements);
		Set<String> assignedBlockIds = new HashSet<>();

		int generatedSequence = 1;
		for (Element element : elements) {
			String blockId = normalizeBlockId(element.attr(BLOCK_ID_ATTRIBUTE));
			if (blockId != null && assignedBlockIds.add(blockId)) {
				element.attr(BLOCK_ID_ATTRIBUTE, blockId);
				continue;
			}
			while (reservedBlockIds.contains(GENERATED_BLOCK_ID_PREFIX + generatedSequence)) {
				generatedSequence++;
			}
			blockId = GENERATED_BLOCK_ID_PREFIX + generatedSequence++;
			element.attr(BLOCK_ID_ATTRIBUTE, blockId);
			reservedBlockIds.add(blockId);
			assignedBlockIds.add(blockId);
		}

		List<ProofreadContentBlock> blocks = new ArrayList<>(elements.size());
		Set<Element> contentBlockElements = Collections.newSetFromMap(new IdentityHashMap<>());
		contentBlockElements.addAll(elements);
		for (int index = 0; index < elements.size(); index++) {
			Element element = elements.get(index);
			ProofreadContentBlock block = new ProofreadContentBlock(element.attr(BLOCK_ID_ATTRIBUTE), index,
					element.tagName(), concatenateDomTextNodes(element));
			blocks.add(block);
		}
		List<ProofreadSearchSegment> searchSegments = buildSearchSegments(elements, blocks, contentBlockElements);

		return new PreparedProofreadContent(body.html(), blocks, searchSegments);
	}

	/**
	 * 唯一解析模型返回的块标识、原文与相邻上下文。
	 * <p>
	 * 指定块内原文仅出现一次时直接定位；出现多次时，上下文必须与原文紧邻并用于唯一消歧。块标识缺失时仅在
	 * 整个文档的非重叠搜索片段中恰好存在一个候选时定位；零个或多个候选均返回
	 * {@link ProofreadAnchorStatus#UNRESOLVED}，不会选择第一个结果，也不会跨嵌套块边界匹配。
	 * </p>
	 * @param prepared 与模型输入相同的准备结果
	 * @param blockId 模型返回的内容块标识；可为空以启用全文唯一回退
	 * @param quote 模型返回的原文
	 * @param contextBefore 紧邻原文之前的上下文；可为空
	 * @param contextAfter 紧邻原文之后的上下文；可为空
	 * @return 确定性解析结果
	 */
	public ProofreadAnchorResolution resolve(PreparedProofreadContent prepared, String blockId, String quote,
			String contextBefore, String contextAfter) {
		Objects.requireNonNull(prepared, "prepared must not be null");
		String requestedBlockId = normalizeBlockId(blockId);
		if (quote == null || quote.isEmpty()) {
			return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.MISSING_QUOTE,
					requestedBlockId, null);
		}

		List<Match> matches;
		ProofreadContentBlock knownBlock = null;
		if (requestedBlockId == null) {
			matches = findMatches(prepared, prepared.searchSegments(), quote, contextBefore, contextAfter);
		}
		else {
			List<ProofreadContentBlock> requestedBlocks = prepared.blocks().stream()
					.filter(block -> requestedBlockId.equals(block.blockId()))
					.toList();
			if (requestedBlocks.isEmpty()) {
				return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.BLOCK_NOT_FOUND,
						requestedBlockId, null);
			}
			if (requestedBlocks.size() > 1) {
				return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.DUPLICATE_BLOCK_ID,
						requestedBlockId, null);
			}
			knownBlock = requestedBlocks.get(0);
			matches = findMatches(knownBlock, knownBlock.text(), 0, quote, null, null);
			if (matches.size() > 1) {
				matches = findMatches(knownBlock, knownBlock.text(), 0, quote, contextBefore, contextAfter);
			}
		}

		if (matches.isEmpty()) {
			return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.NO_MATCH, requestedBlockId,
					knownBlock == null ? null : knownBlock.blockOrder());
		}
		if (matches.size() > 1) {
			return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.AMBIGUOUS_MATCH,
					requestedBlockId, knownBlock == null ? null : knownBlock.blockOrder());
		}

		Match match = matches.get(0);
		long blockIdOccurrences = prepared.blocks().stream()
				.filter(block -> match.block().blockId().equals(block.blockId()))
				.count();
		if (blockIdOccurrences > 1) {
			return ProofreadAnchorResolution.unresolved(ProofreadAnchorUnresolvedReason.DUPLICATE_BLOCK_ID,
					match.block().blockId(), null);
		}
		return ProofreadAnchorResolution.located(match.block(), match.startOffset(), match.endOffset());
	}

	private List<Element> selectContentBlocks(Element body) {
		List<Element> elements = body.select(CONTENT_BLOCK_SELECTOR);
		if (!elements.isEmpty() || concatenateDomTextNodes(body).isBlank()) {
			return elements;
		}

		List<Node> originalNodes = new ArrayList<>(body.childNodes());
		Element paragraph = body.appendElement("p");
		for (Node node : originalNodes) {
			paragraph.appendChild(node);
		}
		return body.select(CONTENT_BLOCK_SELECTOR);
	}

	private Set<String> collectReservedBlockIds(List<Element> elements) {
		Set<String> reservedBlockIds = new HashSet<>();
		for (Element element : elements) {
			String blockId = normalizeBlockId(element.attr(BLOCK_ID_ATTRIBUTE));
			if (blockId != null) {
				reservedBlockIds.add(blockId);
			}
		}
		return reservedBlockIds;
	}

	private List<ProofreadSearchSegment> buildSearchSegments(List<Element> elements,
			List<ProofreadContentBlock> blocks, Set<Element> contentBlockElements) {
		List<ProofreadSearchSegment> segments = new ArrayList<>();
		for (int index = 0; index < elements.size(); index++) {
			SearchSegmentCollector collector = new SearchSegmentCollector(blocks.get(index), segments);
			appendOwnedTextNodes(elements.get(index), contentBlockElements, collector);
			collector.flush();
		}
		return segments;
	}

	private void appendOwnedTextNodes(Node node, Set<Element> contentBlockElements,
			SearchSegmentCollector collector) {
		for (Node child : node.childNodes()) {
			if (child instanceof TextNode textNode) {
				collector.append(textNode.getWholeText());
			}
			else if (child instanceof Element childElement && contentBlockElements.contains(childElement)) {
				collector.skip(concatenateDomTextNodes(childElement).length());
			}
			else {
				appendOwnedTextNodes(child, contentBlockElements, collector);
			}
		}
	}

	private String concatenateDomTextNodes(Element element) {
		StringBuilder result = new StringBuilder();
		appendDomTextNodes(element, result);
		return result.toString();
	}

	private void appendDomTextNodes(Node node, StringBuilder result) {
		for (Node child : node.childNodes()) {
			if (child instanceof TextNode textNode) {
				result.append(textNode.getWholeText());
			}
			else {
				appendDomTextNodes(child, result);
			}
		}
	}

	private List<Match> findMatches(PreparedProofreadContent prepared, List<ProofreadSearchSegment> segments,
			String quote, String prefix, String suffix) {
		List<Match> matches = new ArrayList<>();
		for (ProofreadSearchSegment segment : segments) {
			ProofreadContentBlock block = prepared.blocks().get(segment.blockOrder());
			matches.addAll(findMatches(block, segment.text(), segment.startOffset(), quote, prefix, suffix));
		}
		return matches;
	}

	private List<Match> findMatches(ProofreadContentBlock block, String text, int baseOffset, String quote,
			String prefix, String suffix) {
		List<Match> matches = new ArrayList<>();
		int searchFrom = 0;
		while (searchFrom <= text.length() - quote.length()) {
			int localStartOffset = text.indexOf(quote, searchFrom);
			if (localStartOffset < 0) {
				break;
			}
			int localEndOffset = localStartOffset + quote.length();
			if (matchesPrefix(text, localStartOffset, prefix) && matchesSuffix(text, localEndOffset, suffix)) {
				matches.add(new Match(block, baseOffset + localStartOffset, baseOffset + localEndOffset));
			}
			searchFrom = localStartOffset + 1;
		}
		return matches;
	}

	private boolean matchesPrefix(String text, int startOffset, String prefix) {
		if (prefix == null || prefix.isEmpty()) {
			return true;
		}
		int prefixStart = startOffset - prefix.length();
		return prefixStart >= 0 && text.regionMatches(prefixStart, prefix, 0, prefix.length());
	}

	private boolean matchesSuffix(String text, int endOffset, String suffix) {
		if (suffix == null || suffix.isEmpty()) {
			return true;
		}
		return endOffset + suffix.length() <= text.length()
				&& text.regionMatches(endOffset, suffix, 0, suffix.length());
	}

	private String normalizeBlockId(String value) {
		if (value == null) {
			return null;
		}
		String normalized = value.strip();
		return normalized.isEmpty() ? null : normalized;
	}

	private static final class SearchSegmentCollector {

		private final ProofreadContentBlock block;

		private final List<ProofreadSearchSegment> segments;

		private final StringBuilder text = new StringBuilder();

		private int blockOffset;

		private int segmentStartOffset;

		private SearchSegmentCollector(ProofreadContentBlock block, List<ProofreadSearchSegment> segments) {
			this.block = block;
			this.segments = segments;
		}

		private void append(String value) {
			if (value.isEmpty()) {
				return;
			}
			if (text.isEmpty()) {
				segmentStartOffset = blockOffset;
			}
			text.append(value);
			blockOffset += value.length();
		}

		private void skip(int length) {
			flush();
			blockOffset += length;
		}

		private void flush() {
			if (text.isEmpty()) {
				return;
			}
			segments.add(new ProofreadSearchSegment(block.blockId(), block.blockOrder(), segmentStartOffset,
					text.toString()));
			text.setLength(0);
		}
	}

	private record Match(ProofreadContentBlock block, int startOffset, int endOffset) {
	}

}
