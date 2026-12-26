package com.documind.security;

import com.documind.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import java.time.Clock;

@Configuration
public class AccountSecurity {

	@Bean
	@Profile("demo")
	SecurityFilterChain demo(HttpSecurity http) throws Exception {
		return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
				.csrf(csrf -> csrf.disable()).build();
	}

	@Bean
	@Profile("!demo")
	SecurityFilterChain accounts(HttpSecurity http,
			@Value("${documind.react-ui:false}") boolean reactUi) throws Exception {
		return http.authorizeHttpRequests(auth -> {
					if (reactUi) {
						// The React shell handles sign-in. Document APIs still require a session.
						auth.requestMatchers(HttpMethod.GET, "/", "/index.html", "/sample", "/assets/**",
								"/logo.svg", "/pdf-loader.js", "/pdf.min.mjs", "/pdf.worker.min.mjs",
								"/inter.woff2").permitAll();
					}
					auth.requestMatchers("/signin.html", "/signin.js", "/workspace.css", "/api/v1/session",
							"/api/v1/register", "/api/v1/health", "/error").permitAll()
							.anyRequest().authenticated();
				})
				.addFilterBefore(new AccountThrottle(Clock.systemUTC()), UsernamePasswordAuthenticationFilter.class)
				.formLogin(login -> login.loginPage(reactUi ? "/" : "/signin.html").loginProcessingUrl("/login")
						.defaultSuccessUrl("/", true).failureUrl(reactUi ? "/?error" : "/signin.html?error").permitAll())
				.logout(logout -> logout.logoutSuccessUrl("/signin.html").permitAll())
				.build();
	}

	@Bean
	PasswordEncoder passwords() {
		return new BCryptPasswordEncoder(12);
	}

	@Bean
	UserDetailsService details(UserRepository users) {
		return email -> {
			var account = users.findByEmail(email)
					.orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
			return User.withUsername(account.getEmail()).password(account.getPasswordHash())
					.roles(account.getRole().name()).disabled(!account.isEnabled()
							|| account.getPasswordHash().startsWith("!")).build();
		};
	}

	@Bean
	@Profile("!demo")
	CurrentUserProvider authenticatedOwner(UserRepository users) {
		return () -> {
			var principal = SecurityContextHolder.getContext().getAuthentication();
			return users.findByEmail(principal.getName()).filter(com.documind.entity.User::isEnabled)
					.orElseThrow(() -> new UsernameNotFoundException("Account unavailable"));
		};
	}
}
