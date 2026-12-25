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
			// Preserve the producer's reading order. Sorting every glyph by Y interleaves
			// parallel columns in tagged posters and bilingual handouts.
			stripper.setSortByPosition(false);

			List<ExtractedPage> pages = new ArrayList<>(pageCount);
			boolean hasText = false;
			for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
				stripper.setStartPage(pageNumber);
				stripper.setEndPage(pageNumber);
				String raw = stripper.getText(document);
				if (raw.isBlank() && Boolean.parseBoolean(System.getenv("DOCUMIND_OCR"))) {
					try {
						raw = PageOcr.read(document, pageNumber - 1);
					} catch (IOException error) {
						throw new PdfProcessingException(ApiErrorCode.PDF_TEXT_EMPTY, "Unable to read the scanned page.");
					}
				}
				String content = normalize(raw);
				if (raw.contains("...") || raw.contains("Up to ") || raw.contains("Excesses") || raw.contains("Change")
						|| raw.contains("Ended")) {
					// A separate spatial pass keeps table headers aligned without reordering prose.
					var spatial = new PDFTextStripper();
					spatial.setSortByPosition(true);
					spatial.setStartPage(pageNumber);
					spatial.setEndPage(pageNumber);
					String cells = TableCells.extract(spatial.getText(document));
					if (!cells.isEmpty()) content = cells + "\n" + content;
				}
				hasText = hasText || !content.isBlank();
				pages.add(new ExtractedPage(pageNumber, content));
			}

			if (!hasText) {
				throw new PdfProcessingException(ApiErrorCode.PDF_TEXT_EMPTY,
						"No extractable text was found.");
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
		// Join soft line wraps within a page before chunking. Keep paragraph, list and
		// sentence boundaries so a page heading never crosses a physical page break.
		StringBuilder page = new StringBuilder();
		boolean paragraph = false;
		for (String raw : text.split("\\R")) {
			String line = raw.replaceAll("[\\p{Cc}\\p{Zs}]+", " ").strip();
			if (line.isEmpty()) {
				paragraph = true;
				continue;
			}
			if (!page.isEmpty()) {
				char last = page.charAt(page.length() - 1);
				boolean boundary = paragraph || ".!?。।;".indexOf(last) >= 0
						|| "■•▪".indexOf(line.charAt(0)) >= 0;
				page.append(boundary ? '\n' : ' ');
			}
			page.append(line);
			paragraph = false;
		}
		return page.toString();
	}

	public record ExtractedPdf(int pageCount, List<ExtractedPage> pages) {
	}

	public record ExtractedPage(int pageNumber, String content) {
	}
}
