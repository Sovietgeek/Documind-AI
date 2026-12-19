package com.documind.security;

import com.documind.entity.User;
import com.documind.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Locale;

@RestController
@Profile("!demo")
public class AccountController {
	private final UserRepository users;
	private final PasswordEncoder encoder;

	public AccountController(UserRepository users, PasswordEncoder encoder) {
		this.users = users;
		this.encoder = encoder;
	}

	@GetMapping("/api/v1/session")
	public SessionInfo session(CsrfToken csrf, Principal principal) {
		return new SessionInfo(csrf.getToken(), principal == null ? null : principal.getName());
	}

	@PostMapping("/api/v1/register")
	public ResponseEntity<Void> register(@Valid @RequestBody Registration form) {
		if (form.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			return ResponseEntity.badRequest().build();
		}
		String email = form.email().toLowerCase(Locale.ROOT);
		try {
			users.saveAndFlush(new User(email, encoder.encode(form.password()), null));
		}
		catch (DataIntegrityViolationException conflict) {
			return ResponseEntity.status(409).build();
		}
		return ResponseEntity.status(201).build();
	}

	public record SessionInfo(String csrf, String email) {}
	public record Registration(@NotBlank @Email @Size(max = 255) String email,
			@NotBlank @Size(min = 12, max = 72) String password) {}
}
