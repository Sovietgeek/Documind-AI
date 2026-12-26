package com.documind.service;

import com.documind.config.DocumentProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.PdfProcessingException;
import com.documind.support.SamplePdfFactory;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfExtractionServiceTest {

	private final PdfExtractionService service = new PdfExtractionService(
			new DocumentProperties(DataSize.ofMegabytes(20), 200));

	@Test
	void extractsTextAndPreservesPageNumbers() throws Exception {
		byte[] pdf = SamplePdfFactory.createPdf("First page alpha", "Second page beta");

		PdfExtractionService.ExtractedPdf result = service.extract(pdf);

		assertThat(result.pageCount()).isEqualTo(2);
		assertThat(result.pages()).extracting(PdfExtractionService.ExtractedPage::pageNumber)
				.containsExactly(1, 2);
		assertThat(result.pages().get(0).content()).contains("First page alpha");
		assertThat(result.pages().get(1).content()).contains("Second page beta");
	}

	@Test
	void preservesBlankPagePositions() throws Exception {
		byte[] pdf = SamplePdfFactory.createPdf("First page", "", "Third page");

		PdfExtractionService.ExtractedPdf result = service.extract(pdf);

		assertThat(result.pageCount()).isEqualTo(3);
		assertThat(result.pages().get(1).pageNumber()).isEqualTo(2);
		assertThat(result.pages().get(1).content()).isEmpty();
		assertThat(result.pages().get(2).pageNumber()).isEqualTo(3);
		assertThat(result.pages().get(2).content()).contains("Third page");
	}

	@Test
	void rejectsEncryptedPdf() throws Exception {
		byte[] encrypted = SamplePdfFactory.createEncryptedPdf("secret");

		assertThatThrownBy(() -> service.extract(encrypted))
				.isInstanceOf(PdfProcessingException.class)
				.satisfies(exception -> assertThat(((PdfProcessingException) exception).getCode())
						.isEqualTo(ApiErrorCode.PDF_ENCRYPTED));
	}

	@Test
	void rejectsMalformedPdf() {
		byte[] malformed = "%PDF-1.7\nthis is not a real pdf".getBytes(StandardCharsets.US_ASCII);

		assertThatThrownBy(() -> service.extract(malformed))
				.isInstanceOf(PdfProcessingException.class)
				.satisfies(exception -> assertThat(((PdfProcessingException) exception).getCode())
						.isEqualTo(ApiErrorCode.PDF_MALFORMED));
	}

	@Test
	void rejectsPdfWithoutExtractableText() throws Exception {
		byte[] blank = SamplePdfFactory.createPdf("", "");

		assertThatThrownBy(() -> service.extract(blank))
				.isInstanceOf(PdfProcessingException.class)
				.satisfies(exception -> assertThat(((PdfProcessingException) exception).getCode())
						.isEqualTo(ApiErrorCode.PDF_TEXT_EMPTY));
	}

	@Test
	void rejectsPdfAbovePageLimit() throws Exception {
		PdfExtractionService limited = new PdfExtractionService(
				new DocumentProperties(DataSize.ofMegabytes(20), 2));
		byte[] pdf = SamplePdfFactory.createPdf("One", "Two", "Three");

		assertThatThrownBy(() -> limited.extract(pdf))
				.isInstanceOf(PdfProcessingException.class)
				.satisfies(exception -> assertThat(((PdfProcessingException) exception).getCode())
						.isEqualTo(ApiErrorCode.PDF_TOO_MANY_PAGES));
	}

	@Test
	void blocksActiveOpenActionBeforeReadingPages() throws Exception {
		try (var doc = new org.apache.pdfbox.pdmodel.PDDocument();
			 var bytes = new java.io.ByteArrayOutputStream()) {
			doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
			doc.getDocumentCatalog().setOpenAction(
					new org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript("void(0)"));
			doc.save(bytes);
			assertThatThrownBy(() -> service.extract(bytes.toByteArray()))
					.isInstanceOfSatisfying(PdfProcessingException.class,
							error -> assertThat(error.getCode()).isEqualTo(ApiErrorCode.PDF_UNSAFE_CONTENT));
		}
	}
}
