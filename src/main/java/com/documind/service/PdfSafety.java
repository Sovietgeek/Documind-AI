package com.documind.service;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.PdfProcessingException;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/** Reject active document features and bound text expansion before chunking and inference. */
final class PdfSafety extends PDFTextStripper {
    static final int PAGE_LIMIT = 150_000;
    static final int DOCUMENT_LIMIT = 2_000_000;
    private int glyphs;

    static void checkCatalog(PDDocument document) {
        if (document.isEncrypted()) {
            throw new PdfProcessingException(ApiErrorCode.PDF_ENCRYPTED, "Encrypted PDFs are not supported.");
        }
        COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
        var names = catalog.getCOSDictionary(COSName.NAMES);
        var action = catalog.getCOSDictionary(COSName.OPEN_ACTION);
        var form = catalog.getCOSDictionary(COSName.ACRO_FORM);
        // Plain navigation destinations are allowed. Reject executable open actions and embedded payloads.
        if (catalog.containsKey(COSName.AA)
                || (action != null && !"GoTo".equals(action.getNameAsString(COSName.S)))
                || (names != null && (names.containsKey(COSName.JAVA_SCRIPT) || names.containsKey(COSName.EMBEDDED_FILES)))
                || (form != null && form.containsKey(COSName.XFA))) {
            throw new PdfProcessingException(ApiErrorCode.PDF_UNSAFE_CONTENT,
                    "This PDF contains unsupported interactive content. Export a flat PDF and try again.");
        }
    }

    void beginPage(int page) {
        glyphs = 0;
        setStartPage(page);
        setEndPage(page);
    }

    @Override
    protected void processTextPosition(TextPosition glyph) {
        if (++glyphs > PAGE_LIMIT) throw limitExceeded();
        super.processTextPosition(glyph);
    }

    static PdfProcessingException limitExceeded() {
        return new PdfProcessingException(ApiErrorCode.PDF_LIMIT_EXCEEDED,
                "This PDF is too complex to process. Split it into smaller documents.");
    }
}
