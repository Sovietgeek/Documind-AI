package com.documind.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/** Bound expensive password operations per client on a single application instance. */
final class AccountThrottle extends OncePerRequestFilter {
    private static final int MAX_CLIENTS = 10_000;
    private static final long WINDOW_SECONDS = 60;
    private final Clock clock;
    private final Map<Client, Integer> counts = new HashMap<>();
    private long currentWindow = -1;

    private record Client(String address, String route) {}

    AccountThrottle(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        int limit = switch (path) {
            case "/login" -> 15;
            case "/api/v1/register" -> 10;
            default -> 0;
        };
        if (limit > 0 && "POST".equals(request.getMethod())) {
            // Do not parse caller-supplied forwarding headers here. Trust only the configured ingress.
            long wait = retryAfter(new Client(request.getRemoteAddr(), path), limit);
            if (wait > 0) {
                response.setStatus(429);
                response.setHeader("Retry-After", Long.toString(wait));
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.getWriter().write("""
                        {"status":429,"title":"Too Many Requests","code":"ACCOUNT_RATE_LIMITED",
                         "detail":"Too many attempts. Wait a minute and try again."}
                        """);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    // Only the counter update is serialized. BCrypt and request handling run outside this lock.
    private synchronized long retryAfter(Client client, int limit) {
        long now = clock.instant().getEpochSecond();
        long window = now / WINDOW_SECONDS;
        if (window != currentWindow) {
            counts.clear();
            currentWindow = window;
        }
        int used = counts.getOrDefault(client, 0);
        if (used >= limit || (used == 0 && counts.size() >= MAX_CLIENTS)) {
            return WINDOW_SECONDS - now % WINDOW_SECONDS;
        }
        counts.put(client, used + 1);
        return 0;
    }
}
