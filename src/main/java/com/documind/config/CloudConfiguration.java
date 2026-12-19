package com.documind.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("cloud")
public class CloudConfiguration {

	public CloudConfiguration(Environment environment) {
		if (environment.matchesProfiles("demo")) {
			throw new IllegalStateException("The shared demo profile cannot run in the cloud.");
		}
		boolean ollama = environment.matchesProfiles("ollama");
		if (ollama == environment.matchesProfiles("openai")) {
			throw new IllegalStateException("Select exactly one cloud AI profile, ollama or openai.");
		}
		for (String key : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD", "QDRANT_HOST",
				ollama ? "OLLAMA_BASE_URL" : "OPENAI_API_KEY"}) {
			if (environment.getProperty(key, "").isBlank()) {
				throw new IllegalStateException("Missing cloud setting " + key);
			}
		}
	}
}
