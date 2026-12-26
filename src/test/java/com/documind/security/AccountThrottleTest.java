package com.documind.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.time.Clock;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountThrottleTest {
    private final Clock clock = mock(Clock.class);
    private final AccountThrottle throttle = new AccountThrottle(clock);

    private MockHttpServletResponse submit(String path, String ip) throws Exception {
        var request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(ip);
        var response = new MockHttpServletResponse();
        throttle.doFilter(request, response, (req, res) -> response.setStatus(204));
        return response;
    }

    @Test
    void limitsEachClientAndEndpointUntilTheNextWindow() throws Exception {
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(80));
        for (int i = 0; i < 15; i++) assertEquals(204, submit("/login", "192.0.2.1").getStatus());
        var limited = submit("/login", "192.0.2.1");
        assertEquals(429, limited.getStatus());
        assertEquals("40", limited.getHeader("Retry-After"));
        assertTrue(limited.getContentAsString().contains("ACCOUNT_RATE_LIMITED"));
        assertEquals(204, submit("/login", "192.0.2.2").getStatus());
        assertEquals(204, submit("/api/v1/register", "192.0.2.1").getStatus());
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(120));
        assertEquals(204, submit("/login", "192.0.2.1").getStatus());
    }
}
