package com.documind.sources;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.util.Hashing;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Component
class SnapshotReader {
    static final int MIB = 1024 * 1024;
    record File(String path, String body, String issue, List<RouteExtractor.Route> routes) {}
    record Snapshot(String digest, List<File> files) {}

    private final RouteExtractor extractor;

    SnapshotReader(RouteExtractor extractor) {
        this.extractor = extractor;
    }

    record Input(String name, byte[] bytes) {}

    Snapshot read(List<MultipartFile> uploads) {
        return parseInputs(capture(uploads));
    }

    List<Input> capture(List<MultipartFile> uploads) {
        if (uploads.isEmpty() || uploads.size() > 500
                || uploads.stream().mapToLong(MultipartFile::getSize).sum() > 10L * MIB) {
            throw invalid("Select up to 500 files totalling at most 10 MiB.");
        }
        List<Input> inputs = new ArrayList<>();
        try {
            for (var upload : uploads) {
                String name = upload.getOriginalFilename();
                validatePath(name);
                inputs.add(new Input(name, upload.getBytes()));
            }
            return inputs;
        } catch (IOException e) {
            throw invalid("Cannot read the upload.");
        }
    }

    Snapshot parseInputs(List<Input> uploads) {
        Map<String, byte[]> entries = new TreeMap<>();
        try {
            for (var upload : uploads) {
                String name = upload.name();
                if (name != null && name.endsWith(".zip")) {
                    if (uploads.size() != 1) throw invalid("Upload one ZIP on its own.");
                    unzip(upload.bytes(), entries);
                } else {
                    add(entries, name, upload.bytes());
                }
            }
        } catch (IOException | IllegalArgumentException error) {
            throw invalid("Could not read the snapshot. Check the archive and file names.");
        }
        if (entries.isEmpty()) throw invalid("The snapshot is empty.");
        StringBuilder manifest = new StringBuilder("java-md-v1\n");
        List<File> files = new ArrayList<>();
        entries.forEach((path, bytes) -> {
            manifest.append(Hashing.sha256Hex(bytes)).append(' ').append(path).append('\n');
            files.add(parse(path, bytes));
        });
        long routeCount = files.stream().mapToLong(file -> file.routes().size()).sum();
        if (routeCount > 2000) throw invalid("Split this snapshot into at most 2,000 routes per import.");
        return new Snapshot(Hashing.sha256Hex(manifest.toString().getBytes(StandardCharsets.UTF_8)), files);
    }

    private void unzip(byte[] bytes, Map<String, byte[]> files) throws IOException {
        try (var zip = ZipFile.builder().setSeekableByteChannel(new SeekableInMemoryByteChannel(bytes)).get()) {
            var entries = zip.getEntries();
            int remaining = 40 * MIB;
            int count = 0;
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (++count > 500 || entry.isUnixSymlink() || !zip.canReadEntryData(entry)) {
                    throw invalid("Unsupported ZIP entry or more than 500 entries.");
                }
                validatePath(entry.getName());
                if (entry.isDirectory()) continue;
                try (var stream = zip.getInputStream(entry)) {
                    byte[] body = stream.readNBytes(Math.min(remaining, MIB) + 1);
                    remaining -= body.length;
                    if (remaining < 0) throw invalid("Expanded snapshot exceeds 40 MiB.");
                    add(files, entry.getName(), body);
                }
            }
        }
    }

    private static void validatePath(String path) {
        if (path == null || path.isBlank() || path.length() > 512 || path.startsWith("/")
                || path.contains("\\") || path.contains(":") || path.contains("//")
                || path.codePoints().anyMatch(Character::isISOControl)
                || java.util.Arrays.stream(path.split("/")).anyMatch(p -> p.equals(".") || p.equals(".."))) {
            throw invalid("Unsafe or empty file path.");
        }
    }

    private static void add(Map<String, byte[]> files, String path, byte[] bytes) {
        validatePath(path);
        if (bytes.length > MIB) throw invalid("Each source must fit within 1 MiB.");
        if (!path.endsWith(".java") && !path.endsWith(".md")) {
            throw invalid("Only .java and .md entries are allowed.");
        }
        if (files.putIfAbsent(path, bytes) != null) throw invalid("Duplicate file path.");
    }

    private File parse(String path, byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            if (text.isBlank() || text.indexOf(0) >= 0) throw new CharacterCodingException();
            var routes = path.endsWith(".java") ? extractor.javaRoutes(text) : extractor.markdown(text);
            for (var route : routes) {
                if (route.label().length() > 512 || (route.path() != null && route.path().length() > 1024)) {
                    return new File(path, "", "Route or heading exceeds the preview limit", List.of());
                }
            }
            return new File(path, text, null, routes);
        } catch (CharacterCodingException e) {
            return new File(path, "", "Expected nonempty UTF-8 text", List.of());
        } catch (IllegalArgumentException | StackOverflowError e) {
            return new File(path, "", "Invalid or excessively nested Java source", List.of());
        }
    }

    static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCode.INVALID_REQUEST, detail);
    }
}
