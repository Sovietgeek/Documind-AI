package com.documind.controller;

import com.documind.dto.HealthResponse;
import com.documind.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(HealthController.class)
class HealthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private HealthService healthService;

	@Test
	void returnsOkWhenDatabaseIsUp() throws Exception {
		given(healthService.check()).willReturn(new HealthResponse(
				"UP", "documind", "0.0.1-SNAPSHOT", "UP",
				Instant.parse("2026-01-01T00:00:00Z")));

		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.application").value("documind"))
				.andExpect(jsonPath("$.database").value("UP"));
	}

	@Test
	void returnsServiceUnavailableWhenDatabaseIsDown() throws Exception {
		given(healthService.check()).willReturn(new HealthResponse(
				"DOWN", "documind", "0.0.1-SNAPSHOT", "DOWN",
				Instant.parse("2026-01-01T00:00:00Z")));

		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.status").value("DOWN"))
				.andExpect(jsonPath("$.database").value("DOWN"));
	}
}
