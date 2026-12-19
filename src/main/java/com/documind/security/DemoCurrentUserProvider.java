package com.documind.security;

import com.documind.entity.User;
import com.documind.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * Single-user identity for the explicit loopback demo profile.
 * The matching user is seeded by {@code V2__create_documents.sql}.
 */
@Component
@org.springframework.context.annotation.Profile("demo")
public class DemoCurrentUserProvider implements CurrentUserProvider {

	private static final String DEMO_EMAIL = "demo@documind.local";

	private final UserRepository userRepository;

	public DemoCurrentUserProvider(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public User currentUser() {
		return userRepository.findByEmail(DEMO_EMAIL)
				.orElseThrow(() -> new IllegalStateException(
						"Local demo user is missing. Run the Flyway migrations."));
	}
}
