package com.documind.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FilenameSanitizerTest {

	@Test
	void stripsUnixAndWindowsDirectories() {
		assertThat(FilenameSanitizer.sanitize("../../etc/passwd.pdf")).isEqualTo("passwd.pdf");
		assertThat(FilenameSanitizer.sanitize("C:\\Users\\me\\report.pdf")).isEqualTo("report.pdf");
	}

	@Test
	void removesLeadingDotsAndControlCharacters() {
		assertThat(FilenameSanitizer.sanitize("...hidden.pdf")).isEqualTo("hidden.pdf");
		assertThat(FilenameSanitizer.sanitize("bad\u0000name.pdf")).isEqualTo("bad_name.pdf");
	}

	@Test
	void fallsBackForBlankOrDotOnlyNames() {
		assertThat(FilenameSanitizer.sanitize(null)).isEqualTo("document.pdf");
		assertThat(FilenameSanitizer.sanitize("   ")).isEqualTo("document.pdf");
		assertThat(FilenameSanitizer.sanitize("..")).isEqualTo("document.pdf");
	}

	@Test
	void limitsLengthWhileKeepingPdfExtension() {
		String original = "a".repeat(300) + ".pdf";

		String sanitized = FilenameSanitizer.sanitize(original);

		assertThat(sanitized).hasSize(255).endsWith(".pdf");
	}

	@Test
	void collapsesWhitespace() {
		assertThat(FilenameSanitizer.sanitize("my   report.pdf")).isEqualTo("my report.pdf");
	}
}
