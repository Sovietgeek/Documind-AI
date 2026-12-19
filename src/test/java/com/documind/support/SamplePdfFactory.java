package com.documind.support;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Creates small in-memory PDFs for tests and demos without external fixtures.
 */
public final class SamplePdfFactory {

	private SamplePdfFactory() {
	}

	public static byte[] createPdf(String... pageTexts) throws IOException {
		try (PDDocument document = new PDDocument();
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {

			PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
			for (String pageText : pageTexts) {
				addPage(document, font, pageText);
			}

			document.save(output);
			return output.toByteArray();
		}
	}

	public static byte[] createEncryptedPdf(String pageText) throws IOException {
		try (PDDocument document = new PDDocument();
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {

			addPage(document, new PDType1Font(Standard14Fonts.FontName.HELVETICA), pageText);

			AccessPermission permission = new AccessPermission();
			StandardProtectionPolicy policy = new StandardProtectionPolicy(
					"owner-password", "user-password", permission);
			policy.setEncryptionKeyLength(128);
			document.protect(policy);

			document.save(output);
			return output.toByteArray();
		}
	}

	private static void addPage(PDDocument document, PDType1Font font, String pageText) throws IOException {
		PDPage page = new PDPage(PDRectangle.LETTER);
		document.addPage(page);

		if (pageText == null || pageText.isEmpty()) {
			return;
		}

		try (PDPageContentStream content = new PDPageContentStream(document, page)) {
			content.beginText();
			content.setFont(font, 12);
			content.newLineAtOffset(72, 720);

			String[] lines = pageText.split("\n", -1);
			for (int i = 0; i < lines.length; i++) {
				if (i > 0) {
					content.newLineAtOffset(0, -18);
				}
				if (!lines[i].isEmpty()) {
					content.showText(lines[i]);
				}
			}

			content.endText();
		}
	}
}
