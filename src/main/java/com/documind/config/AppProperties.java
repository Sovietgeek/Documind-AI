package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "documind")
public record AppProperties(
		String name,
		String version
) {
}
