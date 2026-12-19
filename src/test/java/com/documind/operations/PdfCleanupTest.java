package com.documind.operations;

import com.documind.storage.FileStorage;
import com.documind.vector.VectorIndexingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@Transactional
class PdfCleanupTest {
    @Autowired JdbcClient db;

    @Test
    void unavailableVectorStoreKeepsTaskUntilSuccessfulRetry() {
        var files = mock(FileStorage.class);
        var index = mock(VectorIndexingService.class);
        var worker = new PdfCleanup(db, files, index);
        db.sql("INSERT INTO pdf_cleanup(document_id,owner_id,storage_key) VALUES (-42,-7,'synthetic')")
                .update();
        doThrow(new IllegalStateException("offline")).doNothing().when(index).removePoints(-42, -7);
        worker.process();
        assertThat(db.sql("SELECT attempts FROM pdf_cleanup WHERE document_id=-42")
                .query(Integer.class).single()).isOne();
        db.sql("UPDATE pdf_cleanup SET available_at=NOW(6) WHERE document_id=-42").update();
        worker.process();
        assertThat(db.sql("SELECT count(*) FROM pdf_cleanup WHERE document_id=-42")
                .query(Integer.class).single()).isZero();
        verify(files, times(2)).delete("synthetic");
    }
}
