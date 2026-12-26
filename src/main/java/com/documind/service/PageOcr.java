package com.documind.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

/** Local English OCR for pages with no native text. Limit concurrent renders and child processes. */
final class PageOcr {
    private PageOcr() {}

    static synchronized String read(PDDocument pdf, int index) throws IOException {
        var box = pdf.getPage(index).getCropBox();
        float longest = Math.max(box.getWidth(), box.getHeight());
        if (!Float.isFinite(longest) || longest <= 0) return "";
        var image = Files.createTempFile("documind-", ".png");
        var output = image.resolveSibling(image.getFileName() + ".txt");
        try {
            var renderer = new PDFRenderer(pdf);
            renderer.setSubsamplingAllowed(true);
            var bitmap = renderer.renderImage(index, Math.min(3f, 2200f / longest), ImageType.GRAY);
            ImageIO.write(bitmap, "png", image.toFile());
            var process = new ProcessBuilder("tesseract", image.toString(), "stdout", "-l", "eng")
                    .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try {
                // Drain to a file instead of a pipe so dense pages cannot block waitFor.
                if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0)
                    throw new IOException("OCR failed");
                return Files.readString(output);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("OCR interrupted", e);
            } finally {
                process.destroyForcibly();
            }
        } finally {
            Files.deleteIfExists(image);
            Files.deleteIfExists(output);
        }
    }
}
