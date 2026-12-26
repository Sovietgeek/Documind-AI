package com.documind.service;

import com.documind.config.DocumentProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidFileException;
import com.documind.exception.PdfProcessingException;
import com.documind.util.FilenameSanitizer;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Validates uploads before any bytes are extracted or persisted.
 */
@Component
public class PdfUploadValidator {

	private static final Set<String> PDF_CONTENT_TYPES = Set.of(
			MediaType.APPLICATION_PDF_VALUE,
			"application/x-pdf");

	private static final byte[] PDF_MAGIC = { '%', 'P', 'D', 'F', '-' };

	private final DocumentProperties properties;

	public PdfUploadValidator(DocumentProperties properties) {
		this.properties = properties;
	}

	public ValidatedPdfFile validate(MultipartFile file) {
		if (file == null || file.isEmpty() || file.getSize() == 0) {
			throw new InvalidFileException(ApiErrorCode.FILE_EMPTY, "The uploaded file is empty.");
		}

		long maxBytes = properties.maxFileSize().toBytes();
		if (file.getSize() > maxBytes) {
			throw new InvalidFileException(ApiErrorCode.FILE_TOO_LARGE,
					"The PDF exceeds the " + properties.maxFileSize() + " limit.");
		}

		String originalFilename = file.getOriginalFilename();
		if (originalFilename == null || originalFilename.isBlank()) {
			throw new InvalidFileException(ApiErrorCode.INVALID_FILENAME,
					"The uploaded file must have a filename.");
		}

		// Block control characters and bidi overrides that can disguise the visible extension.
		if (originalFilename.length() > 1024 || originalFilename.matches("(?s).*[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069].*")) {
			throw new InvalidFileException(ApiErrorCode.INVALID_FILENAME, "Rename the file and try again.");
		}
		String trimmedFilename = originalFilename.trim();
		if (!trimmedFilename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
			throw new InvalidFileException(ApiErrorCode.UNSUPPORTED_FILE_TYPE,
					"Only PDF files are supported.");
		}

		if (!isPdfContentType(file.getContentType())) {
			throw new InvalidFileException(ApiErrorCode.UNSUPPORTED_FILE_TYPE,
					"The file content type must be application/pdf.");
		}

		byte[] bytes;
		try (var input = file.getInputStream()) {
			// Allocate only the accepted size and verify that the stream matches the multipart metadata.
			long length = file.getSize();
			if (length < 0 || length > Integer.MAX_VALUE || length > maxBytes) {
				throw new InvalidFileException(ApiErrorCode.FILE_TOO_LARGE, "The uploaded file is too large.");
			}
			bytes = new byte[(int) length];
			if (input.readNBytes(bytes, 0, bytes.length) != bytes.length || input.read() != -1) {
				throw new InvalidFileException(ApiErrorCode.FILE_READ_ERROR, "Incomplete upload. Try again.");
			}
		}
		catch (IOException exception) {
			throw new InvalidFileException(ApiErrorCode.FILE_READ_ERROR,
					"The uploaded file could not be read.");
		}

		if (bytes.length == 0) {
			throw new InvalidFileException(ApiErrorCode.FILE_EMPTY, "The uploaded file is empty.");
		}
		if (bytes.length > maxBytes) {
			throw new InvalidFileException(ApiErrorCode.FILE_TOO_LARGE,
					"The PDF exceeds the " + properties.maxFileSize() + " limit.");
		}
		if (!startsWithPdfMagic(bytes)) {
			throw new InvalidFileException(ApiErrorCode.UNSUPPORTED_FILE_TYPE,
					"The file does not contain a valid PDF header.");
		}

		// Cheap envelope checks before persisting a queued payload. PDFBox still parses the full document.
		String tail = new String(bytes, Math.max(0, bytes.length - 1024), Math.min(bytes.length, 1024),
				StandardCharsets.ISO_8859_1);
		if (!tail.stripTrailing().endsWith("%%EOF")) {
			throw new PdfProcessingException(ApiErrorCode.PDF_MALFORMED, "The PDF is incomplete. Export it again.");
		}
		return new ValidatedPdfFile(FilenameSanitizer.sanitize(trimmedFilename),
				MediaType.APPLICATION_PDF_VALUE, bytes);
	}

	private boolean isPdfContentType(String contentType) {
		if (contentType == null) {
			return false;
		}
		String baseType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
		return PDF_CONTENT_TYPES.contains(baseType);
	}

	private boolean startsWithPdfMagic(byte[] bytes) {
		if (bytes.length < 9) {
			return false;
		}
		for (int i = 0; i < PDF_MAGIC.length; i++) {
			if (bytes[i] != PDF_MAGIC[i]) {
				return false;
			}
		}
		return (bytes[5] == '1' || bytes[5] == '2') && bytes[6] == '.'
				&& bytes[7] >= '0' && bytes[7] <= '9' && (bytes[8] == '\n' || bytes[8] == '\r');
	}

	/**
	 * Validated upload data. The filename is already sanitized for display.
	 */
	public record ValidatedPdfFile(String filename, String mimeType, byte[] bytes) {
	}
}
