package com.documind.sources;

import com.documind.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GitHubSnapshotTest {
    private final GitHubSnapshot github = new GitHubSnapshot();

    @Test
    void acceptsOnlyRepositoryRoots() {
        assertThat(GitHubSnapshot.repository("https://github.com/team/demo.git/")).isEqualTo("team/demo");
        for (String url : List.of("http://github.com/a/b", "https://github.com.example.org/a/b",
                "https://github.com/a/..", "https://github.com/a/b/tree/main", "https://github.com/a/b?ref=x",
                "https://github.com/a/%2f", "https://user@github.com/a/b")) {
            assertThatThrownBy(() -> GitHubSnapshot.repository(url)).isInstanceOf(ApiException.class);
        }
    }

    @Test
    void preservesRelativePathsAndUsesCommitFromArchive() throws Exception {
        byte[] zip = archive(12, "demo-HEAD/src/A.java", "demo-HEAD/README.md", "demo-HEAD/app.js");
        var result = github.unpack("team/demo", zip);
        assertThat(result.release()).isEqualTo("team/demo@abcdef012345");
        assertThat(result.files()).extracting(SnapshotReader.Input::name).containsExactly("src/A.java", "README.md");
    }

    @Test
    void rejectsUnsafeOrEmptySnapshots() {
        for (String name : List.of("repo/../README.md", "repo/package.json", "README.md")) {
            assertThatThrownBy(() -> github.unpack("team/demo", archive(10, name)))
                    .isInstanceOf(ApiException.class);
        }
    }

    @Test
    void enforcesExpandedSourceSize() {
        assertThatThrownBy(() -> github.unpack("team/demo", archive(SnapshotReader.MIB + 1, "repo/A.java")))
                .isInstanceOf(ApiException.class).hasMessageContaining("1 MiB");
    }

    private byte[] archive(int size, String... names) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            zip.setComment("abcdef0123456789abcdef0123456789abcdef01");
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[size]);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
