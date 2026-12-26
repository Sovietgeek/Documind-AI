package com.documind.service;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.exception.InvalidFileException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UploadCapacityTest {
    @Mock PdfUploadValidator validator;
    @InjectMocks DocumentService service;

    @Test
    void busyRequestsDoNotReadFilesAndFailuresReleaseCapacity() throws Exception {
        var file = new MockMultipartFile("file", new byte[]{1});
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        when(validator.validate(file)).thenAnswer(call -> {
            started.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS));
            throw new InvalidFileException(ApiErrorCode.FILE_READ_ERROR, "Read failed.");
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            Runnable upload = () -> assertThrows(InvalidFileException.class, () -> service.upload(file));
            var first = pool.submit(upload);
            var second = pool.submit(upload);
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                var error = assertThrows(ApiException.class, () -> service.upload(file));
                assertEquals(ApiErrorCode.PROCESSING_BUSY, error.getCode());
                verify(validator, times(2)).validate(file);
            } finally {
                release.countDown();
            }
            first.get();
            second.get();
            upload.run();
        }
    }
}
