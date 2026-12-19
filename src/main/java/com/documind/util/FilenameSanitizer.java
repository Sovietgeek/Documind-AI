package com.documind.util;

import java.util.Locale;

/**
 * Produces a safe display filename. Uploaded content is always written under an
 * application-generated storage key, so this value is never used as a path.
 */
public final class FilenameSanitizer {

	private static final int MAX_LENGTH = 255;
	private static final String FALLBACK = "document.pdf";

	private FilenameSanitizer() {
	}

	public static String sanitize(String originalFilename) {
		if (originalFilename == null) {
			return FALLBACK;
		}

		String name = originalFilename.replace('\\', '/');
		int lastSlash = name.lastIndexOf('/');
		if (lastSlash >= 0) {
			name = name.substring(lastSlash + 1);
		}

		name = name.replaceAll("\\p{Cntrl}", "_").trim();
		name = name.replaceAll("\\s+", " ");

		while (name.startsWith(".")) {
			name = name.substring(1);
		}

		if (name.isBlank()) {
			return FALLBACK;
		}

		if (name.length() > MAX_LENGTH) {
			String extension = name.toLowerCase(Locale.ROOT).endsWith(".pdf")
					? name.substring(name.length() - 4)
					: "";
			name = name.substring(0, MAX_LENGTH - extension.length()) + extension;
		}

		return name;
	}
}
