package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiTenderDocxExporterVisualTests {

	private final AiTenderDocxExporter exporter = new AiTenderDocxExporter();

	@Test
	void shouldEmbedEnabledInfographicAfterAnchorParagraph() throws Exception {
		AiTenderProjectEntity project = new AiTenderProjectEntity();
		project.setProjectName("信息图导出测试");
		AiTenderSectionEntity section = new AiTenderSectionEntity();
		section.setId(101L);
		section.setTitle("实施流程");
		section.setLevel(1);
		section.setSortOrder(1);
		section.setContentMd("第一段说明。\n\n流程依次分为准备、执行和验收。\n\n最后一段说明。");
		AiTenderVisualAsset visual = new AiTenderVisualAsset(section.getId(), "图 1-1 实施流程",
				"流程依次分为准备、执行和验收。", png());

		byte[] bytes = exporter.export(project, List.of(section), List.of(visual));

		try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
			assertThat(document.getAllPictures()).hasSize(1);
			assertThat(document.getParagraphs())
				.extracting(paragraph -> paragraph.getText())
				.contains("图 1-1 实施流程");
			int anchorIndex = paragraphIndex(document, "流程依次分为准备、执行和验收。");
			int captionIndex = paragraphIndex(document, "图 1-1 实施流程");
			int tailIndex = paragraphIndex(document, "最后一段说明。");
			assertThat(anchorIndex).isLessThan(captionIndex);
			assertThat(captionIndex).isLessThan(tailIndex);
		}
	}

	@Test
	void shouldFallBackToSectionEndWhenAnchorIsMissing() throws Exception {
		AiTenderProjectEntity project = new AiTenderProjectEntity();
		project.setProjectName("锚点降级测试");
		AiTenderSectionEntity section = new AiTenderSectionEntity();
		section.setId(102L);
		section.setTitle("指标说明");
		section.setLevel(1);
		section.setSortOrder(1);
		section.setContentMd("正文最后一段。");
		AiTenderVisualAsset visual = new AiTenderVisualAsset(section.getId(), "图 2-1 指标说明", "不存在的锚点",
				png());

		byte[] bytes = exporter.export(project, List.of(section), List.of(visual));

		try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
			assertThat(document.getAllPictures()).hasSize(1);
			assertThat(paragraphIndex(document, "正文最后一段。"))
				.isLessThan(paragraphIndex(document, "图 2-1 指标说明"));
		}
	}

	private int paragraphIndex(XWPFDocument document, String text) {
		for (int index = 0; index < document.getParagraphs().size(); index++) {
			if (document.getParagraphs().get(index).getText().contains(text)) {
				return index;
			}
		}
		return -1;
	}

	private byte[] png() throws Exception {
		BufferedImage image = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(Color.WHITE);
			graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
			graphics.setColor(new Color(59, 130, 246));
			graphics.fillRect(20, 20, 280, 140);
		}
		finally {
			graphics.dispose();
		}
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return output.toByteArray();
	}

}
