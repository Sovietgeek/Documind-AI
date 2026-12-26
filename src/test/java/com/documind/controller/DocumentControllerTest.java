package com.documind.controller;

import com.documind.dto.DocumentChunkResponse;
import com.documind.dto.DocumentResponse;
import com.documind.dto.PageResponse;
import com.documind.entity.DocumentStatus;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidFileException;
import com.documind.service.DocumentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private DocumentService documentService;

	@Test
	void uploadReturnsCreatedWithLocation() throws Exception {
		DocumentResponse response = new DocumentResponse(
				42L, "sample.pdf", "application/pdf", 1234L,
				"a".repeat(64), 3, 3, DocumentStatus.INDEXED, null,
				Instant.parse("2026-12-04T00:00:02Z"),
				Instant.parse("2026-12-04T00:00:00Z"),
				Instant.parse("2026-12-04T00:00:01Z"));
		given(documentService.upload(any())).willReturn(response);

		MockMultipartFile file = new MockMultipartFile(
				"file", "sample.pdf", "application/pdf",
				"%PDF-1.7".getBytes());

		mockMvc.perform(multipart("/api/v1/documents").file(file))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/documents/42"))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.id").value(42))
				.andExpect(jsonPath("$.originalFilename").value("sample.pdf"))
				.andExpect(jsonPath("$.pageCount").value(3))
				.andExpect(jsonPath("$.chunkCount").value(3))
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.indexedAt").value("2026-12-04T00:00:02Z"));
	}

	@Test
	void uploadReturnsProblemDetailForInvalidFile() throws Exception {
		given(documentService.upload(any())).willThrow(
				new InvalidFileException(ApiErrorCode.FILE_EMPTY, "The uploaded file is empty."));

		MockMultipartFile file = new MockMultipartFile(
				"file", "empty.pdf", "application/pdf", new byte[0]);

		mockMvc.perform(multipart("/api/v1/documents").file(file))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("FILE_EMPTY"))
				.andExpect(jsonPath("$.detail").value("The uploaded file is empty."));
	}

	@Test
	void chunksReturnsChunkMetadataWithoutVectors() throws Exception {
		DocumentChunkResponse chunk = new DocumentChunkResponse(
				7L, 0, 2, "chunk text", 4, 10, "b".repeat(64),
				"4f1c9f5a-1c0e-4a8f-9f6d-31a3f6e2a001");
		given(documentService.chunks(eq(42L), any()))
				.willReturn(new PageResponse<>(List.of(chunk), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/documents/{id}/chunks", 42))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].chunkIndex").value(0))
				.andExpect(jsonPath("$.content[0].pageNumber").value(2))
				.andExpect(jsonPath("$.content[0].content").value("chunk text"))
				.andExpect(jsonPath("$.content[0].tokenCount").value(4))
				.andExpect(jsonPath("$.content[0].vector").doesNotExist())
				.andExpect(jsonPath("$.content[0].embedding").doesNotExist());
	}

	@Test
	void invalidPaginationReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/documents").param("page", "-1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));
	}

	@Test
	void hidesInfrastructureDetailsAndReturnsRetryableStatus() throws Exception {
		given(documentService.upload(any())).willThrow(
				new org.springframework.dao.TransientDataAccessResourceException("private database details"));

		mockMvc.perform(multipart("/api/v1/documents").file("file", new byte[]{1}))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("PROCESSING_BUSY"))
				.andExpect(jsonPath("$.detail").value("The service is temporarily busy. Please try again shortly."));
	}

	@Test
	void malformedMultipartIsAClientError() throws Exception {
		given(documentService.upload(any())).willThrow(
				new org.springframework.web.multipart.MultipartException("private parser details"));

		mockMvc.perform(multipart("/api/v1/documents").file("file", new byte[]{1}))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}
}
