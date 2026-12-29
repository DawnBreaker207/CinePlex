package com.dawn.catalog.service;

import com.dawn.common.core.exception.wrapper.InternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TmdbProxyServiceTest {

    @Test
    void missingApiKey_failsWithServiceUnavailable() {
        TmdbProxyService service = new TmdbProxyService();
        ReflectionTestUtils.setField(service, "apiKey", "");

        assertThatThrownBy(() -> service.searchMovies("The Matrix", "en-US"))
                .isInstanceOf(InternalServiceException.class)
                .matches(error -> ((InternalServiceException) error).getStatus()
                        == HttpStatus.SERVICE_UNAVAILABLE);
    }
}
