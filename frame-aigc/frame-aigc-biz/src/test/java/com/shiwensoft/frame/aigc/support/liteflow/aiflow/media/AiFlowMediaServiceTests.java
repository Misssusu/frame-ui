package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import feign.Request;
import feign.Response;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiFlowMediaServiceTests {

	@Mock
	private RemoteFileService remoteFileService;

	private AiFlowMediaService service;

	@BeforeEach
	void setUp() {
		AiKnowledgeProperties properties = new AiKnowledgeProperties();
		properties.getVision().setDpi(100);
		service = new AiFlowMediaService(remoteFileService, properties);
	}

	@Test
	void keepsJpegAndPngMimeTypesInUploadOrder() throws Exception {
		byte[] jpeg = image("jpg", Color.RED);
		byte[] png = image("png", Color.BLUE);
		when(remoteFileService.getFile("first.jpg")).thenReturn(response(jpeg));
		when(remoteFileService.getFile("second.png")).thenReturn(response(png));

		List<AiFlowMedia> result = service
			.resolve(List.of(mediaRef("first.jpg", "first.jpg", "image/jpeg", jpeg.length),
					mediaRef("second.png", "second.png", "image/png", png.length)));

		assertThat(result).extracting(AiFlowMedia::mediaType).containsExactly("image/jpeg", "image/png");
		assertThat(result.get(0).bytes()).isEqualTo(jpeg);
		assertThat(result.get(1).bytes()).isEqualTo(png);
	}

	@Test
	void rendersPdfPagesInOrderUntilImageLimit() throws Exception {
		byte[] firstImage = image("png", Color.RED);
		byte[] pdf = pdf(Color.GREEN, Color.BLUE, Color.YELLOW, Color.MAGENTA);
		when(remoteFileService.getFile("first.png")).thenReturn(response(firstImage));
		when(remoteFileService.getFile("document.pdf")).thenReturn(response(pdf));

		List<AiFlowMedia> result = service
			.resolve(List.of(mediaRef("first.png", "first.png", "image/png", firstImage.length),
					mediaRef("document.pdf", "document.pdf", "application/pdf", pdf.length)));

		assertThat(result).hasSize(5);
		assertThat(result).extracting(AiFlowMedia::mediaType)
			.containsExactly("image/png", "image/png", "image/png", "image/png", "image/png");
		assertColor(result.get(0).bytes(), Color.RED);
		assertColor(result.get(1).bytes(), Color.GREEN);
		assertColor(result.get(2).bytes(), Color.BLUE);
		assertColor(result.get(3).bytes(), Color.YELLOW);
		assertColor(result.get(4).bytes(), Color.MAGENTA);
	}

	@Test
	void rejectsWhenRenderedImagesExceedLimit() throws Exception {
		byte[] firstImage = image("png", Color.RED);
		byte[] pdf = pdf(Color.GREEN, Color.BLUE, Color.YELLOW, Color.MAGENTA, Color.BLACK);
		when(remoteFileService.getFile("first.png")).thenReturn(response(firstImage));
		when(remoteFileService.getFile("document.pdf")).thenReturn(response(pdf));

		assertThatThrownBy(() -> service.resolve(List.of(mediaRef("first.png", "first.png", "image/png", firstImage.length),
				mediaRef("document.pdf", "document.pdf", "application/pdf", pdf.length))))
			.isInstanceOf(FlowException.class)
			.hasMessageContaining("5张");
	}

	@Test
	void rejectsTotalSizeAboveTenMegabytes() {
		byte[] first = new byte[6 * 1024 * 1024];
		byte[] second = new byte[6 * 1024 * 1024];
		when(remoteFileService.getFile("first.png")).thenReturn(response(first));
		when(remoteFileService.getFile("second.png")).thenReturn(response(second));

		assertThatThrownBy(() -> service.resolve(List.of(mediaRef("first.png", "first.png", "image/png", first.length),
				mediaRef("second.png", "second.png", "image/png", second.length))))
			.isInstanceOf(FlowException.class)
			.hasMessageContaining("10MB");
	}

	private Map<String, Object> mediaRef(String fileName, String originalName, String contentType, long size) {
		return Map.of("fileName", fileName, "originalName", originalName, "contentType", contentType, "size", size);
	}

	private byte[] image(String format, Color color) throws Exception {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < image.getWidth(); x++) {
			for (int y = 0; y < image.getHeight(); y++) {
				image.setRGB(x, y, color.getRGB());
			}
		}
		try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			ImageIO.write(image, format, output);
			return output.toByteArray();
		}
	}

	private byte[] pdf(Color... pageColors) throws Exception {
		try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			for (Color color : pageColors) {
				PDPage page = new PDPage(new PDRectangle(72, 72));
				document.addPage(page);
				try (PDPageContentStream content = new PDPageContentStream(document, page)) {
					content.setNonStrokingColor(color);
					content.addRect(0, 0, 72, 72);
					content.fill();
				}
			}
			document.save(output);
			return output.toByteArray();
		}
	}

	private void assertColor(byte[] bytes, Color expected) throws Exception {
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
		Color actual = new Color(image.getRGB(image.getWidth() / 2, image.getHeight() / 2));
		assertThat(actual.getRed()).isCloseTo(expected.getRed(), within(5));
		assertThat(actual.getGreen()).isCloseTo(expected.getGreen(), within(5));
		assertThat(actual.getBlue()).isCloseTo(expected.getBlue(), within(5));
	}

	private org.assertj.core.data.Offset<Integer> within(int value) {
		return org.assertj.core.data.Offset.offset(value);
	}

	private Response response(byte[] bytes) {
		Request request = Request.create(Request.HttpMethod.GET, "http://localhost/file", Map.of(), null,
				StandardCharsets.UTF_8);
		return Response.builder().status(200).reason("OK").request(request).body(bytes).build();
	}

}
