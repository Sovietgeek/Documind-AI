package com.documind.service;

import com.documind.config.AppProperties;
import com.documind.dto.HealthResponse;
import com.documind.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class HealthService {

	private static final Logger log = LoggerFactory.getLogger(HealthService.class);

	private final UserRepository userRepository;
	private final AppProperties appProperties;

	public HealthService(UserRepository userRepository, AppProperties appProperties) {
		this.userRepository = userRepository;
		this.appProperties = appProperties;
	}

	public HealthResponse check() {
		boolean databaseUp = isDatabaseReachable();
		String status = databaseUp ? "UP" : "DOWN";

		return new HealthResponse(
				status,
				appProperties.name(),
				appProperties.version(),
				status,
				Instant.now()
		);
	}

	private boolean isDatabaseReachable() {
		try {
			userRepository.count();
			return true;
		}
		catch (DataAccessException ex) {
			log.warn("Database health check failed: {}", ex.getMessage());
			return false;
		}
	}
}
