package com.documind.sources;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.documind.sources.SnapshotReader.MIB;
import static com.documind.sources.SnapshotReader.invalid;

@Component
class GitHubSnapshot {
    record Target(String repository, Integer number) {
        String ref() {
            return number == null ? "HEAD" : "refs/pull/" + number + "/head";
        }
    }
    record Download(String release, List<SnapshotReader.Input> files, String commit) {}

    private static final Pattern WEB_URL = Pattern.compile(
            "https://github[.]com/([a-zA-Z0-9][a-zA-Z0-9-]{0,38})/([a-zA-Z0-9_.-]{1,104})(?:/pull/([1-9][0-9]{0,8}))?/?");
    private static final int LIMIT = 10 * MIB;

    static Target target(String url) {
        var match = WEB_URL.matcher(url.strip());
        if (!match.matches()) throw invalid("Enter a public GitHub repository or pull request URL.");
        String name = match.group(2).replaceFirst("[.]git$", "");
        if (name.isEmpty() || name.length() > 100 || name.equals(".") || name.equals("..")) {
            throw invalid("Invalid GitHub repository name.");
        }
        return new Target(match.group(1) + "/" + name, match.group(3) == null ? null : Integer.valueOf(match.group(3)));
    }

    Download fetch(Target target) {
        try {
            return unpack(target, download(target));
        } catch (IOException error) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, ApiErrorCode.GITHUB_UNAVAILABLE,
                    "Could not read the GitHub snapshot. Retry later or upload source files.");
        }
    }

    private byte[] download(Target target) throws IOException {
        var uri = URI.create("https://codeload.github.com/" + target.repository() + "/zip/" + target.ref());
        var connection = (HttpsURLConnection) uri.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", "DocuMind");
        try {
            int status = connection.getResponseCode();
            if (status == 404) throw invalid("Check the repository URL and public access.");
            if (status != 200) throw new IOException("GitHub returned " + status);
            if (connection.getContentLengthLong() > LIMIT) throw invalid("GitHub ZIP exceeds 10 MiB.");
            try (var stream = connection.getInputStream()) {
                byte[] bytes = stream.readNBytes(LIMIT + 1);
                if (bytes.length > LIMIT) throw invalid("GitHub ZIP exceeds 10 MiB.");
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    Download unpack(Target target, byte[] archive) throws IOException {
        List<SnapshotReader.Input> files = new ArrayList<>();
        int remaining = LIMIT;
        try (var zip = ZipFile.builder().setSeekableByteChannel(new SeekableInMemoryByteChannel(archive)).get()) {
            var entries = zip.getEntries();
            int count = 0;
            String root = null;
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (++count > 5000) throw invalid("GitHub ZIP exceeds 5,000 entries.");
                String name = entry.getName();
                SnapshotReader.validatePath(name);
                int slash = name.indexOf('/');
                if (slash < 1) throw invalid("Expected a GitHub archive root.");
                if (root == null) root = name.substring(0, slash + 1);
                if (!name.startsWith(root)) throw invalid("Unexpected GitHub archive layout.");
                if (entry.isDirectory() || !(name.endsWith(".java") || name.endsWith(".md"))) continue;
                if (entry.isUnixSymlink() || !zip.canReadEntryData(entry)) throw invalid("Unsupported source entry.");
                if (files.size() >= 500) throw invalid("GitHub import exceeds 500 sources.");
                try (var stream = zip.getInputStream(entry)) {
                    byte[] bytes = stream.readNBytes(Math.min(remaining, MIB) + 1);
                    remaining -= bytes.length;
                    if (remaining < 0 || bytes.length > MIB) throw invalid("Limit sources to 1 MiB each and 10 MiB total.");
                    files.add(new SnapshotReader.Input(name.substring(slash + 1), bytes));
                }
            }
        }
        if (files.isEmpty()) throw invalid("No Java or Markdown files found in the default branch.");
        String sha = commit(archive);
        String suffix = target.number() == null ? "" : "#" + target.number();
        suffix += "@" + (sha == null ? "HEAD" : sha.substring(0, 12));
        String repo = target.repository();
        return new Download(repo.substring(0, Math.min(80 - suffix.length(), repo.length())) + suffix, files, sha);
    }

    private String commit(byte[] archive) {
        // GitHub git-archive ZIPs normally end with the 40-character commit comment.
        int end = archive.length - 62;
        if (end >= 0 && archive[end] == 'P' && archive[end + 1] == 'K'
                && archive[end + 2] == 5 && archive[end + 3] == 6
                && archive[end + 20] == 40 && archive[end + 21] == 0) {
            String sha = new String(archive, end + 22, 40, StandardCharsets.US_ASCII);
            if (sha.matches("[0-9a-f]{40}")) return sha;
        }
        return null;
    }
}
