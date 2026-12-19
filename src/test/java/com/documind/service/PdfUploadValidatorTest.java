package com.documind.service;

import com.documind.config.DocumentProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidFileException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfUploadValidatorTest {

	private static final byte[] PDF_BYTES = "%PDF-1.7\nbody".getBytes(StandardCharsets.US_ASCII);

	private final PdfUploadValidator validator = new PdfUploadValidator(
			new DocumentProperties(DataSize.ofMegabytes(20), 200));

	@Test
	void acceptsValidPdfAndSanitizesFilename() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "..\\..\\reports\\quarterly.pdf", "application/pdf", PDF_BYTES);

		PdfUploadValidator.ValidatedPdfFile result = validator.validate(file);

		assertThat(result.filename()).isEqualTo("quarterly.pdf");
		assertThat(result.mimeType()).isEqualTo("application/pdf");
		assertThat(result.bytes()).isEqualTo(PDF_BYTES);
	}

	@Test
	void acceptsPdfContentTypeWithParameters() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "report.PDF", "application/pdf; charset=binary", PDF_BYTES);

		assertThat(validator.validate(file).filename()).isEqualTo("report.PDF");
	}

	@Test
	void rejectsEmptyFile() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "empty.pdf", "application/pdf", new byte[0]);

		assertError(() -> validator.validate(file), ApiErrorCode.FILE_EMPTY);
	}

	@Test
	void rejectsWrongExtension() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "notes.txt", "application/pdf", PDF_BYTES);

		assertError(() -> validator.validate(file), ApiErrorCode.UNSUPPORTED_FILE_TYPE);
	}

	@Test
	void rejectsWrongContentType() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "notes.pdf", "text/plain", PDF_BYTES);

		assertError(() -> validator.validate(file), ApiErrorCode.UNSUPPORTED_FILE_TYPE);
	}

	@Test
	void rejectsMissingFilename() {
		MockMultipartFile file = new MockMultipartFile(
				"file", null, "application/pdf", PDF_BYTES);

		assertError(() -> validator.validate(file), ApiErrorCode.INVALID_FILENAME);
	}

	@Test
	void rejectsFakePdfHeader() {
		MockMultipartFile file = new MockMultipartFile(
				"file", "fake.pdf", "application/pdf",
				"not a pdf".getBytes(StandardCharsets.US_ASCII));

		assertError(() -> validator.validate(file), ApiErrorCode.UNSUPPORTED_FILE_TYPE);
	}

	@Test
	void rejectsFileAboveConfiguredLimit() {
		PdfUploadValidator limited = new PdfUploadValidator(
				new DocumentProperties(DataSize.ofKilobytes(1), 200));
		byte[] tooLarge = new byte[2048];
		System.arraycopy(PDF_BYTES, 0, tooLarge, 0, 5);
		MockMultipartFile file = new MockMultipartFile(
				"file", "large.pdf", "application/pdf", tooLarge);

		assertError(() -> limited.validate(file), ApiErrorCode.FILE_TOO_LARGE);
	}

	private void assertError(ThrowingCallable action, ApiErrorCode expectedCode) {
		assertThatThrownBy(action)
				.isInstanceOf(InvalidFileException.class)
				.satisfies(exception -> assertThat(((InvalidFileException) exception).getCode())
						.isEqualTo(expectedCode));
	}
}
