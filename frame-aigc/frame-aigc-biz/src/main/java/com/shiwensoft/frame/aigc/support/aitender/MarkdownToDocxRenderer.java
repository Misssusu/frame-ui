package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import org.apache.poi.xwpf.usermodel.Borders;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFHyperlinkRun;
import org.apache.poi.xwpf.usermodel.XWPFNumbering;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableBody;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTShd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * 使用 CommonMark 语法树将 Markdown 渲染为原生 Word 内容。
 */
final class MarkdownToDocxRenderer {

	private static final List<Extension> EXTENSIONS = List.of(TablesExtension.create());

	private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();

	private static final String CODE_FONT = "Consolas";

	private static final int MAX_HEADING_LEVEL = 9;

	void render(XWPFDocument document, String markdown, int parentHeadingLevel) {
		Node root = PARSER.parse(markdown);
		RenderContext context = new RenderContext(document, parentHeadingLevel);
		renderBlocks(root.getFirstChild(), context, 0);
	}

	private void renderBlocks(Node node, RenderContext context, int quoteDepth) {
		for (Node current = node; current != null; current = current.getNext()) {
			if (current instanceof Heading heading) {
				XWPFParagraph paragraph = context.document().createParagraph();
				int requestedLevel = context.parentHeadingLevel() + heading.getLevel();
				int headingLevel = Math.min(requestedLevel, MAX_HEADING_LEVEL);
				InlineStyle inlineStyle = InlineStyle.NORMAL;
				if (requestedLevel <= MAX_HEADING_LEVEL) {
					paragraph.setStyle("Heading" + headingLevel);
				}
				else {
					inlineStyle = inlineStyle.withBold();
				}
				renderInlines(heading.getFirstChild(), paragraph, inlineStyle, context);
				paragraph.getRuns().forEach(run -> run.setFontSize(Math.max(11, 21 - headingLevel)));
			}
			else if (current instanceof Paragraph paragraph) {
				XWPFParagraph wordParagraph = context.document().createParagraph();
				applyQuoteIndent(wordParagraph, quoteDepth);
				renderInlines(paragraph.getFirstChild(), wordParagraph, InlineStyle.NORMAL, context);
			}
			else if (current instanceof BulletList bulletList) {
				renderList(bulletList, context, quoteDepth, 0, false);
			}
			else if (current instanceof OrderedList orderedList) {
				renderList(orderedList, context, quoteDepth, 0, true);
			}
			else if (current instanceof BlockQuote blockQuote) {
				renderBlocks(blockQuote.getFirstChild(), context, quoteDepth + 1);
			}
			else if (current instanceof FencedCodeBlock codeBlock) {
				renderCodeBlock(context.document(), codeBlock.getLiteral());
			}
			else if (current instanceof IndentedCodeBlock codeBlock) {
				renderCodeBlock(context.document(), codeBlock.getLiteral());
			}
			else if (current instanceof ThematicBreak) {
				XWPFParagraph paragraph = context.document().createParagraph();
				paragraph.setBorderBottom(Borders.SINGLE);
			}
			else if (current instanceof TableBlock tableBlock) {
				renderTable(tableBlock, context);
			}
			else if (current instanceof HtmlBlock htmlBlock) {
				context.document().createParagraph().createRun().setText(stripHtmlTags(htmlBlock.getLiteral()));
			}
		}
	}

	private void renderList(Node list, RenderContext context, int quoteDepth, int level, boolean ordered) {
		int startNumber = list instanceof OrderedList orderedList ? orderedList.getStartNumber() : 1;
		BigInteger numberId = createNumbering(context.document(), ordered, startNumber);
		for (Node child = list.getFirstChild(); child != null; child = child.getNext()) {
			if (!(child instanceof ListItem)) {
				continue;
			}
			boolean firstParagraph = true;
			for (Node itemChild = child.getFirstChild(); itemChild != null; itemChild = itemChild.getNext()) {
				if (itemChild instanceof Paragraph paragraph) {
					XWPFParagraph wordParagraph = context.document().createParagraph();
					applyQuoteIndent(wordParagraph, quoteDepth);
					if (firstParagraph) {
						wordParagraph.setNumID(numberId);
						wordParagraph.setNumILvl(BigInteger.valueOf(Math.min(level, 8)));
						firstParagraph = false;
					}
					else {
						wordParagraph.setIndentationLeft((level + 1) * 720);
					}
					renderInlines(paragraph.getFirstChild(), wordParagraph, InlineStyle.NORMAL, context);
				}
				else if (itemChild instanceof BulletList nestedBulletList) {
					renderList(nestedBulletList, context, quoteDepth, level + 1, false);
				}
				else if (itemChild instanceof OrderedList nestedOrderedList) {
					renderList(nestedOrderedList, context, quoteDepth, level + 1, true);
				}
				else if (itemChild instanceof BlockQuote blockQuote) {
					renderBlocks(blockQuote.getFirstChild(), context, quoteDepth + 1);
				}
				else if (itemChild instanceof FencedCodeBlock codeBlock) {
					renderCodeBlock(context.document(), codeBlock.getLiteral());
				}
			}
		}
	}

	private BigInteger createNumbering(XWPFDocument document, boolean ordered, int startNumber) {
		XWPFNumbering numbering = document.getNumbering();
		if (numbering == null) {
			numbering = document.createNumbering();
		}
		CTAbstractNum abstractNum = CTAbstractNum.Factory.newInstance();
		abstractNum.setAbstractNumId(BigInteger.ZERO);
		for (int level = 0; level <= 8; level++) {
			CTLvl wordLevel = abstractNum.addNewLvl();
			wordLevel.setIlvl(BigInteger.valueOf(level));
			wordLevel.addNewStart().setVal(BigInteger.valueOf(level == 0 ? startNumber : 1));
			wordLevel.addNewNumFmt().setVal(ordered ? STNumberFormat.DECIMAL : STNumberFormat.BULLET);
			wordLevel.addNewLvlText().setVal(ordered ? "%" + (level + 1) + "." : bulletForLevel(level));
			wordLevel.addNewPPr().addNewInd().setLeft(BigInteger.valueOf((level + 1L) * 720L));
			wordLevel.getPPr().getInd().setHanging(BigInteger.valueOf(360));
		}
		BigInteger abstractNumberId = numbering.addAbstractNum(new XWPFAbstractNum(abstractNum));
		return numbering.addNum(abstractNumberId);
	}

	private String bulletForLevel(int level) {
		return switch (level % 3) {
			case 1 -> "○";
			case 2 -> "▪";
			default -> "•";
		};
	}

	private void renderCodeBlock(XWPFDocument document, String code) {
		XWPFParagraph paragraph = document.createParagraph();
		paragraph.setIndentationLeft(360);
		paragraph.setSpacingBefore(120);
		paragraph.setSpacingAfter(120);
		CTShd shading = paragraph.getCTP().addNewPPr().addNewShd();
		shading.setFill("F2F2F2");
		XWPFRun run = paragraph.createRun();
		run.setFontFamily(CODE_FONT);
		appendTextWithBreaks(run, StrUtil.removeSuffix(code, StrUtil.LF));
	}

	private void renderTable(TableBlock tableBlock, RenderContext context) {
		List<TableRowData> rows = new ArrayList<>();
		collectTableRows(tableBlock.getFirstChild(), false, rows);
		if (CollUtil.isEmpty(rows)) {
			return;
		}
		int columnCount = rows.stream().mapToInt(row -> row.cells().size()).max().orElse(1);
		XWPFTable table = context.document().createTable(rows.size(), columnCount);
		table.setWidth("100%");
		for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
			TableRowData sourceRow = rows.get(rowIndex);
			XWPFTableRow targetRow = table.getRow(rowIndex);
			for (int columnIndex = 0; columnIndex < columnCount; columnIndex++) {
				XWPFTableCell targetCell = targetRow.getCell(columnIndex);
				XWPFParagraph paragraph = targetCell.getParagraphs().get(0);
				if (columnIndex < sourceRow.cells().size()) {
					TableCell sourceCell = sourceRow.cells().get(columnIndex);
					applyTableAlignment(paragraph, sourceCell);
					renderInlines(sourceCell.getFirstChild(), paragraph,
							sourceRow.header() ? InlineStyle.BOLD : InlineStyle.NORMAL, context);
				}
				if (sourceRow.header()) {
					targetCell.setColor("EAF0FF");
				}
			}
		}
	}

	private void applyTableAlignment(XWPFParagraph paragraph, TableCell cell) {
		if (cell.getAlignment() == TableCell.Alignment.CENTER) {
			paragraph.setAlignment(ParagraphAlignment.CENTER);
		}
		else if (cell.getAlignment() == TableCell.Alignment.RIGHT) {
			paragraph.setAlignment(ParagraphAlignment.RIGHT);
		}
	}

	private void collectTableRows(Node node, boolean header, List<TableRowData> rows) {
		for (Node current = node; current != null; current = current.getNext()) {
			if (current instanceof TableHead) {
				collectTableRows(current.getFirstChild(), true, rows);
			}
			else if (current instanceof TableBody) {
				collectTableRows(current.getFirstChild(), false, rows);
			}
			else if (current instanceof TableRow) {
				List<TableCell> cells = new ArrayList<>();
				for (Node cell = current.getFirstChild(); cell != null; cell = cell.getNext()) {
					if (cell instanceof TableCell tableCell) {
						cells.add(tableCell);
					}
				}
				rows.add(new TableRowData(cells, header));
			}
		}
	}

	private void renderInlines(Node node, XWPFParagraph paragraph, InlineStyle style, RenderContext context) {
		for (Node current = node; current != null; current = current.getNext()) {
			if (current instanceof Text text) {
				appendRun(paragraph, text.getLiteral(), style);
			}
			else if (current instanceof StrongEmphasis) {
				renderInlines(current.getFirstChild(), paragraph, style.withBold(), context);
			}
			else if (current instanceof Emphasis) {
				renderInlines(current.getFirstChild(), paragraph, style.withItalic(), context);
			}
			else if (current instanceof Code code) {
				appendRun(paragraph, code.getLiteral(), style.withCode());
			}
			else if (current instanceof Link link) {
				appendHyperlink(paragraph, plainText(link), link.getDestination(), style);
			}
			else if (current instanceof Image image) {
				appendImageReference(paragraph, image, style);
			}
			else if (current instanceof SoftLineBreak) {
				appendRun(paragraph, StrUtil.SPACE, style);
			}
			else if (current instanceof HardLineBreak) {
				paragraph.createRun().addBreak();
			}
			else if (current instanceof HtmlInline htmlInline) {
				appendRun(paragraph, stripHtmlTags(htmlInline.getLiteral()), style);
			}
			else if (current.getFirstChild() != null) {
				renderInlines(current.getFirstChild(), paragraph, style, context);
			}
		}
	}

	private void appendRun(XWPFParagraph paragraph, String text, InlineStyle style) {
		XWPFRun run = paragraph.createRun();
		applyStyle(run, style);
		run.setText(text);
	}

	private void appendHyperlink(XWPFParagraph paragraph, String text, String destination, InlineStyle style) {
		XWPFHyperlinkRun run = paragraph.createHyperlinkRun(destination);
		applyStyle(run, style);
		run.setColor("0563C1");
		run.setUnderline(UnderlinePatterns.SINGLE);
		run.setText(text);
	}

	private void appendImageReference(XWPFParagraph paragraph, Image image, InlineStyle style) {
		String alt = plainText(image);
		String label = StrUtil.isBlank(alt) ? "图片" : "图片：" + alt;
		if (StrUtil.isNotBlank(image.getDestination())) {
			appendHyperlink(paragraph, label, image.getDestination(), style);
		}
		else {
			appendRun(paragraph, label, style);
		}
	}

	private void applyStyle(XWPFRun run, InlineStyle style) {
		run.setBold(style.bold());
		run.setItalic(style.italic());
		if (style.code()) {
			run.setFontFamily(CODE_FONT);
			run.setColor("C7254E");
		}
	}

	private void appendTextWithBreaks(XWPFRun run, String text) {
		String[] lines = text.split("\\R", -1);
		for (int index = 0; index < lines.length; index++) {
			if (index > 0) {
				run.addBreak();
			}
			run.setText(lines[index]);
		}
	}

	private String plainText(Node parent) {
		StringBuilder text = new StringBuilder();
		appendPlainText(parent.getFirstChild(), text);
		return text.toString();
	}

	private void appendPlainText(Node node, StringBuilder text) {
		for (Node current = node; current != null; current = current.getNext()) {
			if (current instanceof Text literal) {
				text.append(literal.getLiteral());
			}
			else if (current instanceof Code code) {
				text.append(code.getLiteral());
			}
			else if (current instanceof SoftLineBreak || current instanceof HardLineBreak) {
				text.append(StrUtil.SPACE);
			}
			else if (current.getFirstChild() != null) {
				appendPlainText(current.getFirstChild(), text);
			}
		}
	}

	private void applyQuoteIndent(XWPFParagraph paragraph, int quoteDepth) {
		if (quoteDepth > 0) {
			paragraph.setIndentationLeft(Math.min(quoteDepth, 8) * 360);
			paragraph.setBorderLeft(Borders.SINGLE);
		}
	}

	private String stripHtmlTags(String html) {
		return html.replaceAll("<[^>]+>", StrUtil.EMPTY);
	}

	private record RenderContext(XWPFDocument document, int parentHeadingLevel) {
	}

	private record InlineStyle(boolean bold, boolean italic, boolean code) {

		private static final InlineStyle NORMAL = new InlineStyle(false, false, false);

		private static final InlineStyle BOLD = new InlineStyle(true, false, false);

		private InlineStyle withBold() {
			return new InlineStyle(true, italic, code);
		}

		private InlineStyle withItalic() {
			return new InlineStyle(bold, true, code);
		}

		private InlineStyle withCode() {
			return new InlineStyle(bold, italic, true);
		}

	}

	private record TableRowData(List<TableCell> cells, boolean header) {
	}

}
