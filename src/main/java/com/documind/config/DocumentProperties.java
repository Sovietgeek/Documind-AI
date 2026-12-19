package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "documind.documents")
public record DocumentProperties(DataSize maxFileSize, int maxPages) {

	public DocumentProperties {
		if (maxFileSize == null || maxFileSize.toBytes() <= 0) {
			maxFileSize = DataSize.ofMegabytes(20);
		}
		if (maxPages <= 0) {
			maxPages = 200;
		}
	}
}
