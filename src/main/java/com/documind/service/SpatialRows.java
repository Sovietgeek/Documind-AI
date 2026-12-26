package com.documind.service;

import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** Keep native reading order for prose. Independently reconstruct aligned numeric rows from glyph coordinates. */
final class SpatialRows extends PDFTextStripper {
    private static final Pattern NUMBER = Pattern.compile("[(+−-]?[£€$]?\\d+(?:,\\d{3})*(?:\\.\\d+)?%?\\)?");
    private static final Pattern PERIOD = Pattern.compile("(?i)(?:FY\\s*)?(?:19|20)\\d{2}|FY\\d{2}|Q[1-4]|\\d{1,2}/\\d{1,2}/\\d{4}");
    private static final Pattern SCALE = Pattern.compile("(?i)\\b(?:in |\\()(thousands|millions|billions)\\b");
    private final NavigableMap<Float, List<TextPosition>> lines = new TreeMap<>();

    SpatialRows() throws IOException {
        setSortByPosition(true);
    }

    @Override
    protected void writeString(String text, List<TextPosition> glyphs) throws IOException {
        super.writeString(text, glyphs);
        for (var glyph : glyphs) {
            float y = glyph.getYDirAdj();
            Float nearby = lines.ceilingKey(y - 2);
            float key = nearby != null && nearby <= y + 2 ? nearby : y;
            lines.computeIfAbsent(key, ignored -> new ArrayList<>()).add(glyph);
        }
    }

    record Word(String text, float x, float end) {
        float center() { return (x + end) / 2; }
    }

    private static List<Word> words(List<TextPosition> glyphs) {
        glyphs.sort(Comparator.comparingDouble(TextPosition::getXDirAdj));
        List<Word> words = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        float start = 0, end = 0;
        for (var glyph : glyphs) {
            String token = glyph.getUnicode();
            if (token == null) continue;
            float x = glyph.getXDirAdj();
            if (!text.isEmpty() && (token.isBlank() || x - end > Math.max(1, glyph.getWidthOfSpace() * .55))) {
                words.add(new Word(text.toString(), start, end));
                text.setLength(0);
            }
            if (token.isBlank()) continue;
            if (text.isEmpty()) start = x;
            text.append(token);
            end = x + glyph.getWidthDirAdj();
        }
        if (!text.isEmpty()) words.add(new Word(text.toString(), start, end));
        return words;
    }

    String extractRows() {
        return extract(lines.values().stream().map(SpatialRows::words).filter(row -> !row.isEmpty()).toList());
    }

    static String extract(List<List<Word>> rows) {
        List<String> result = new ArrayList<>();
        List<Word> headers = List.of();
        String scale = "";

        for (int i = 0; i < rows.size() && result.size() < 60; i++) {
            var row = rows.get(i);
            String line = join(row);
            var unit = SCALE.matcher(line);
            if (unit.find()) scale = " " + unit.group(1).toLowerCase(Locale.ROOT).replaceFirst("s$", "");
            var periods = row.stream().filter(w -> PERIOD.matcher(w.text).matches()).toList();
            if (periods.size() >= 2 && row.stream().noneMatch(w -> NUMBER.matcher(w.text).matches() && !PERIOD.matcher(w.text).matches())) {
                // Repeated years require a parent header. Never guess which group a value belongs to.
                headers = periods.stream().map(Word::text).distinct().count() == periods.size() ? periods : List.of();
                continue;
            }
            int first = 0;
            while (first < row.size() && !NUMBER.matcher(row.get(first).text).matches()) first++;
            if (first == 0 || first == row.size()) {
                // Section labels can span several lines. Long prose or numeric continuations
                // end the table, while short headings leave the column anchors intact.
                if (first == 0 || row.size() > 8 || (line.endsWith(".") && !line.endsWith(".."))) headers = List.of();
                continue;
            }
            String label = join(row.subList(0, first)).replaceFirst("[ .£€$]+$", "").strip();
            if (label.length() < 2 || label.length() > 100 || label.contains("|") || !label.matches(".*\\p{L}.*")) continue;
            var numbers = row.subList(first, row.size()).stream().filter(w -> NUMBER.matcher(w.text).matches()).toList();
            if (numbers.size() < 2 || numbers.size() > 12) continue;
            var columns = headers;
            // Non-date headers are usable when their tokens align one-to-one with numeric columns.
            if (columns.isEmpty() && i > 0) {
                var previous = rows.get(i - 1);
                float left = numbers.getFirst().x - 12;
                columns = previous.stream().filter(w -> w.center() >= left).toList();
                if (columns.size() != numbers.size() || columns.stream().anyMatch(w -> !w.text.matches("\\p{L}+"))) continue;
            }
            if (columns.size() != numbers.size()) continue;
            var cells = new ArrayList<String>();
            for (int j = 0; j < columns.size(); j++) {
                Word header = columns.get(j), value = numbers.get(j);
                // Validate both centered and right-aligned columns. Skip the entire row after a mismatch.
                float distance = Math.min(Math.abs(header.center() - value.center()), Math.abs(header.end - value.end));
                // Scale tolerance with column spacing instead of assuming a fixed page size.
                float leftGap = j == 0 ? Float.MAX_VALUE : header.center() - columns.get(j - 1).center();
                float rightGap = j + 1 == columns.size() ? Float.MAX_VALUE : columns.get(j + 1).center() - header.center();
                if (distance >= Math.min(leftGap, rightGap) / 2) break;
                String amount = value.text.replace('−', '-').replaceFirst("^\\((.*)\\)$", "-$1");
                if (!amount.endsWith("%") && !label.toLowerCase(Locale.ROOT).contains("per share")) amount += scale;
                cells.add(header.text + " = " + amount);
            }
            if (cells.size() == columns.size() && new HashSet<>(columns.stream().map(Word::text).toList()).size() == columns.size()) {
                headers = columns;
                result.add("Grid | " + label + " | " + String.join(" ; ", cells));
            }
        }
        return String.join("\n", result);
    }

    private static String join(List<Word> words) {
        return String.join(" ", words.stream().map(Word::text).toList());
    }
}
