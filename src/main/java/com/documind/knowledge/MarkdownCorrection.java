package com.documind.knowledge;

import com.documind.sources.SourceService.Evidence;

import java.util.Optional;
import java.util.regex.Pattern;

record MarkdownCorrection(String original, String proposed, String markdown) {
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");
    private static final Pattern ROUTE = Pattern.compile(
            "^(\\h*(?:[-*] +)?`?)([A-Z]+)(`?\\h+`?)(/[^`\\s]+)(`?\\h*)$");

    // Edit one evidence line only. Keep the snapshot's indentation and line endings.
    static Optional<MarkdownCorrection> create(String text, Evidence guide, Evidence code) {
        var breaks = LINE_BREAK.matcher(text);
        int start = 0;
        for (int line = 1; line < guide.firstLine(); line++) {
            if (!breaks.find()) return Optional.empty();
            start = breaks.end();
        }
        int end = breaks.find() ? breaks.start() : text.length();
        String original = text.substring(start, end);
        var match = ROUTE.matcher(original);
        if (!match.matches() || !match.group(2).equals(guide.verb()) || !match.group(4).equals(guide.path())
                || !code.path().matches("/[a-zA-Z0-9_./{}~%+-]*")) {
            return Optional.empty();
        }
        String proposed = match.group(1) + code.verb() + match.group(3) + code.path() + match.group(5);
        return Optional.of(new MarkdownCorrection(original, proposed,
                text.substring(0, start) + proposed + text.substring(end)));
    }
}
