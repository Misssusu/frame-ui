package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.aippt.AipptPptxValidator;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptPptxValidatorTests {

	private final AipptPptxValidator validator = new AipptPptxValidator(new AipptOnlyOfficeProperties());

	@Test
	void acceptsMinimalPptxPackage() {
		validator.validate("deck.pptx", pptx());
	}

	@Test
	void rejectsWrongExtensionAndIncompleteZip() {
		assertThatThrownBy(() -> validator.validate("deck.zip", pptx())).isInstanceOf(AipptBadRequestException.class);
		assertThatThrownBy(() -> validator.validate("deck.pptx", zip("[Content_Types].xml")))
			.isInstanceOf(AipptBadRequestException.class);
	}

	private byte[] pptx() {
		return zip("[Content_Types].xml", "ppt/presentation.xml", "ppt/slides/slide1.xml");
	}

	private byte[] zip(String... entries) {
		try {
			ByteArrayOutputStream output = new ByteArrayOutputStream();
			try (ZipOutputStream zip = new ZipOutputStream(output)) {
				for (String name : entries) {
					zip.putNextEntry(new ZipEntry(name));
					zip.write("<xml/>".getBytes());
					zip.closeEntry();
				}
			}
			return output.toByteArray();
		}
		catch (Exception exception) {
			throw new IllegalStateException(exception);
		}
	}
}
