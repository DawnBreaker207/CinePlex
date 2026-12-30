package com.dawn.catalog.service;

import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.exception.wrapper.InternalServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class TmdbProxyService {

    private static final String TMDB_BASE_URL = "https://api.themoviedb.org/3";

    @Value("${dawn.tmdb.api-key:}")
    private String apiKey;

    public JsonNode searchMovies(String query, String language) {
        return get("/search/movie", query, language);
    }

    public JsonNode getMovie(Long tmdbId, String language) {
        return get("/movie/" + tmdbId, null, language);
    }

    private JsonNode get(String path, String query, String language) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new InternalServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "TMDB integration is not configured");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(Constants.EXTERNAL_CONNECT_TIMEOUT_SECONDS));
        requestFactory.setReadTimeout(Duration.ofSeconds(Constants.EXTERNAL_READ_TIMEOUT_SECONDS));
        JsonNode result = RestClient.builder()
                .baseUrl(TMDB_BASE_URL)
                .requestFactory(requestFactory)
                .build()
                .get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path(path)
                            .queryParam("language", language);
                    if (query != null) {
                        builder.queryParam("query", query).queryParam("page", 1);
                    }
                    return builder.build();
                })
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(JsonNode.class);
        if (result == null) {
            throw new InternalServiceException("TMDB returned an empty response");
        }
        return result;
    }
}
