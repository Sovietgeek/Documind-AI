package com.documind.dto;

import java.time.Instant;

/**
 * Public health-check response.
 *
 * @param status      overall application status: UP or DOWN
 * @param application application name
 * @param version     application version
 * @param database    database status: UP or DOWN
 * @param timestamp   time the check was performed, in UTC
 */
public record HealthResponse(
		String status,
		String application,
		String version,
		String database,
		Instant timestamp
) {
}
