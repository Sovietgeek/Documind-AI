package com.documind.operations;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@Configuration
@Profile("!demo")
public class ApiBudget implements WebMvcConfigurer, HandlerInterceptor {
    private final Map<String, Integer> requests = new HashMap<>();
    private long window;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/**");
    }

    synchronized boolean admit(String key, long minute, int limit) {
        if (minute != window) {
            requests.clear();
            window = minute;
        }
        if (requests.size() >= 10000 && !requests.containsKey(key)) return false;
        return requests.merge(key, 1, Integer::sum) <= limit;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        String path = request.getServletPath();
        boolean registration = path.endsWith("/register");
        boolean expensive = path.endsWith("/search") || ("POST".equals(request.getMethod())
                && path.matches(".*/(ask|questions|draft|documents|reindex|imports|imports/jobs|imports/jobs/github)/?"));
        if (!registration && !expensive) return true;
        String key = registration || request.getUserPrincipal() == null
                ? "ip:" + request.getRemoteAddr() : "account:" + request.getUserPrincipal().getName();
        long now = System.currentTimeMillis() / 1000;
        if (admit(key, now / 60, registration ? 20 : 90)) return true;
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(60 - now % 60));
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"detail\":\"Rate limit reached. Please retry in a minute.\"}");
        return false;
    }
}
