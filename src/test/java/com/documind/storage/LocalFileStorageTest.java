package com.documind.storage;

import com.documind.config.StorageProperties;
import com.documind.exception.StorageException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageTest {

	@TempDir
	Path tempDir;

	@Test
	void storesReadsAndDeletesAFile() {
		LocalFileStorage storage = new LocalFileStorage(new StorageProperties(tempDir.resolve("uploads")));
		byte[] content = "content".getBytes(StandardCharsets.UTF_8);

		String storageKey = storage.store(content);

		assertThat(storageKey).endsWith(".pdf").doesNotContain("..").doesNotStartWith("/");
		assertThat(Files.exists(tempDir.resolve("uploads").resolve(storageKey))).isTrue();
		assertThat(storage.read(storageKey)).isEqualTo(content);

		storage.delete(storageKey);
		assertThatThrownBy(() -> storage.read(storageKey)).isInstanceOf(StorageException.class);
	}

	@Test
	void generatesUniqueKeys() {
		LocalFileStorage storage = new LocalFileStorage(new StorageProperties(tempDir));

		assertThat(storage.store(new byte[] { 1 })).isNotEqualTo(storage.store(new byte[] { 2 }));
	}

	@Test
	void rejectsKeysThatEscapeTheStorageRoot() {
		LocalFileStorage storage = new LocalFileStorage(new StorageProperties(tempDir));

		assertThatThrownBy(() -> storage.read("../../outside.pdf"))
				.isInstanceOf(StorageException.class);
		assertThatThrownBy(() -> storage.delete("../../outside.pdf"))
				.isInstanceOf(StorageException.class);
	}
}
