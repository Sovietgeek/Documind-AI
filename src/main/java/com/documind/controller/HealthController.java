package com.documind.controller;

import com.documind.dto.HealthResponse;
import com.documind.service.HealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liveness/readiness endpoint for the application and its database connection.
 *
 * <p>Returns 200 when the database is reachable and 503 when it is not. The
 * actuator {@code /actuator/health} endpoint remains available for platform
 * probes; this endpoint is the stable public contract for clients.</p>
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

	private final HealthService healthService;

	public HealthController(HealthService healthService) {
		this.healthService = healthService;
	}

	@GetMapping("/health")
	public ResponseEntity<HealthResponse> health() {
		HealthResponse response = healthService.check();
		HttpStatus status = "UP".equals(response.status())
				? HttpStatus.OK
				: HttpStatus.SERVICE_UNAVAILABLE;
		return ResponseEntity.status(status).body(response);
	}
}
