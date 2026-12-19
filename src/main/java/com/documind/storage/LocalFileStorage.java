package com.documind.storage;

import com.documind.config.StorageProperties;
import com.documind.exception.StorageException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Stores files under a configured local directory.
 *
 * <p>The storage key is generated from the UTC date and a UUID, for example
 * {@code 2026/12/3f2c...pdf}. The client-supplied filename never participates
 * in path construction.</p>
 */
@Component
public class LocalFileStorage implements FileStorage {

	private static final DateTimeFormatter KEY_DATE = DateTimeFormatter.ofPattern("yyyy/MM");

	private final Path root;

	public LocalFileStorage(StorageProperties properties) {
		this.root = properties.root().toAbsolutePath().normalize();
		try {
			Files.createDirectories(root);
		}
		catch (IOException exception) {
			throw new StorageException("Could not initialize document storage.", exception);
		}
	}

	@Override
	public String store(byte[] content) {
		String storageKey = LocalDate.now(ZoneOffset.UTC).format(KEY_DATE)
				+ "/" + UUID.randomUUID() + ".pdf";
		Path target = resolve(storageKey);

		try {
			Files.createDirectories(target.getParent());
			Files.write(target, content, StandardOpenOption.CREATE_NEW);
			return storageKey;
		}
		catch (IOException exception) {
			throw new StorageException("Could not store the uploaded file.", exception);
		}
	}

	@Override
	public byte[] read(String storageKey) {
		Path target = resolve(storageKey);
		try {
			return Files.readAllBytes(target);
		}
		catch (IOException exception) {
			throw new StorageException("Could not read the stored file.", exception);
		}
	}

	@Override
	public void delete(String storageKey) {
		Path target = resolve(storageKey);
		try {
			Files.deleteIfExists(target);
		}
		catch (IOException exception) {
			throw new StorageException("Could not delete the stored file.", exception);
		}
	}

	private Path resolve(String storageKey) {
		if (storageKey == null || storageKey.isBlank()) {
			throw new StorageException("Invalid storage key.", null);
		}

		Path target = root.resolve(storageKey).normalize();
		if (target.equals(root) || !target.startsWith(root)) {
			throw new StorageException("Invalid storage key.", null);
		}
		return target;
	}
}
