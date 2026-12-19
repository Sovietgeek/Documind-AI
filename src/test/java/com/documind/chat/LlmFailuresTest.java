package com.documind.chat;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.LlmException;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import org.junit.jupiter.api.Test;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class LlmFailuresTest {

	@Test
	void mapsNestedTimeouts() {
		LlmException exception = LlmFailures.classify(
				new RuntimeException(new SocketTimeoutException("read timed out")));

		assertThat(exception).isNotNull();
		assertThat(exception.getCode()).isEqualTo(ApiErrorCode.LLM_TIMEOUT);
	}

	@Test
	void mapsRateLimits() {
		OpenAIServiceException rateLimit = mock(OpenAIServiceException.class);
		given(rateLimit.statusCode()).willReturn(429);

		LlmException exception = LlmFailures.classify(rateLimit);

		assertThat(exception).isNotNull();
		assertThat(exception.getCode()).isEqualTo(ApiErrorCode.LLM_RATE_LIMITED);
	}

	@Test
	void mapsClientErrorsToConfigurationProblems() {
		for (int status : new int[] { 400, 401, 403, 404, 422 }) {
			OpenAIServiceException clientError = mock(OpenAIServiceException.class);
			given(clientError.statusCode()).willReturn(status);

			assertThat(LlmFailures.classify(clientError).getCode())
					.as("status %s", status)
					.isEqualTo(ApiErrorCode.LLM_CONFIGURATION_ERROR);
		}
	}

	@Test
	void mapsServerErrorsToUnavailable() {
		OpenAIServiceException serverError = mock(OpenAIServiceException.class);
		given(serverError.statusCode()).willReturn(500);

		assertThat(LlmFailures.classify(serverError).getCode())
				.isEqualTo(ApiErrorCode.LLM_UNAVAILABLE);
	}

	@Test
	void mapsIoAndGenericProviderFailuresToUnavailable() {
		assertThat(LlmFailures.classify(new OpenAIIoException("connection reset")).getCode())
				.isEqualTo(ApiErrorCode.LLM_UNAVAILABLE);
		assertThat(LlmFailures.classify(new OpenAIException("provider failure")).getCode())
				.isEqualTo(ApiErrorCode.LLM_UNAVAILABLE);
	}

	@Test
	void leavesUnknownFailuresToTheCaller() {
		assertThat(LlmFailures.classify(new IllegalStateException("programming error"))).isNull();
	}
}
