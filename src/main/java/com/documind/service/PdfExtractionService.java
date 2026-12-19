package com.documind.service;

import com.documind.config.DocumentProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.PdfProcessingException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts text page by page, preserving 1-based PDF page numbers.
 */
@Service
public class PdfExtractionService {

	private final DocumentProperties properties;

	public PdfExtractionService(DocumentProperties properties) {
		this.properties = properties;
	}

	public ExtractedPdf extract(byte[] pdfBytes) {
		try (PDDocument document = Loader.loadPDF(pdfBytes)) {
			int pageCount = document.getNumberOfPages();
			if (pageCount == 0) {
				throw new PdfProcessingException(ApiErrorCode.PDF_MALFORMED,
						"The PDF does not contain any pages.");
			}
			if (pageCount > properties.maxPages()) {
				throw new PdfProcessingException(ApiErrorCode.PDF_TOO_MANY_PAGES,
						"The PDF exceeds the " + properties.maxPages() + " page limit.");
			}

			PDFTextStripper stripper = new PDFTextStripper();
			stripper.setSortByPosition(true);

			List<ExtractedPage> pages = new ArrayList<>(pageCount);
			boolean hasText = false;
			for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
				stripper.setStartPage(pageNumber);
				stripper.setEndPage(pageNumber);
				String content = normalize(stripper.getText(document));
				hasText = hasText || !content.isBlank();
				pages.add(new ExtractedPage(pageNumber, content));
			}

			if (!hasText) {
				throw new PdfProcessingException(ApiErrorCode.PDF_TEXT_EMPTY,
						"No extractable text was found. Scanned or image-only PDFs are not supported yet.");
			}

			return new ExtractedPdf(pageCount, List.copyOf(pages));
		}
		catch (InvalidPasswordException exception) {
			throw new PdfProcessingException(ApiErrorCode.PDF_ENCRYPTED,
					"Password-protected PDFs are not supported.");
		}
		catch (IOException exception) {
			throw new PdfProcessingException(ApiErrorCode.PDF_MALFORMED,
					"The PDF is malformed or could not be read.");
		}
	}

	private String normalize(String text) {
		return text.replace("\r\n", "\n").replace('\r', '\n').strip();
	}

	public record ExtractedPdf(int pageCount, List<ExtractedPage> pages) {
	}

	public record ExtractedPage(int pageNumber, String content) {
	}
}
