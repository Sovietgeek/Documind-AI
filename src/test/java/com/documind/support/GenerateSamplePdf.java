package com.documind.support;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Utility for regenerating the checked-in demo PDF:
 * {@code java -cp ... com.documind.support.GenerateSamplePdf samples/documind-sample.pdf}
 */
public final class GenerateSamplePdf {

	private GenerateSamplePdf() {
	}

	public static void main(String[] args) throws Exception {
		if (args.length != 1) {
			throw new IllegalArgumentException("Usage: GenerateSamplePdf <output.pdf>");
		}

		byte[] pdf = SamplePdfFactory.createPdf(
				"""
				DocuMind AI - Phase 2 Sample Document
				This PDF was generated for the document upload and extraction demo.
				It contains three pages of selectable digital text.""",
				"""
				Page 2 - Document Management
				Uploads are validated by extension, content type, size, and PDF header.
				Text is extracted page by page and stored in MySQL.""",
				"""
				Page 3 - Extraction Verification
				Page numbers are preserved as 1-based values.
				No embeddings or vector search are part of Phase 2.""");

		Path output = Path.of(args[0]);
		if (output.getParent() != null) {
			Files.createDirectories(output.getParent());
		}
		Files.write(output, pdf);
		System.out.println("Wrote " + pdf.length + " bytes to " + output.toAbsolutePath());
	}
}
