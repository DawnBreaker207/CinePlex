package com.dawn.catalog.controller;

import com.dawn.catalog.dto.request.MovieRequest;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.catalog.internal.MovieService;
import com.dawn.catalog.service.TmdbProxyService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.dto.response.ResponsePage;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/movie")
@Tag(name = "Movie", description = "Operations related to movie")
@RequiredArgsConstructor
public class MovieController {

    private final MovieService movieService;
    private final TmdbProxyService tmdbProxyService;

    @GetMapping("")
    public ResponseObject<ResponsePage<MovieResponse>> findAll(@ModelAttribute MovieRequest m, Pageable pageable) {
        return ResponseObject.success(movieService.findAll(m, pageable));
    }

    @GetMapping("/{id}")
    public ResponseObject<MovieResponse> findById(@PathVariable Long id) {
        return ResponseObject.success(movieService.findById(id));
    }

    @GetMapping("/filmId/{id}")
    public ResponseObject<MovieResponse> findByMovieId(@PathVariable String id) {
        return ResponseObject.success(movieService.findByMovieId(id));
    }

    @GetMapping("/tmdb/search")
    @RateLimiter(name = "limit")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    public ResponseObject<JsonNode> searchTmdbMovies(
            @RequestParam String query,
            @RequestParam(defaultValue = "vi-VN") String language) {
        return ResponseObject.success(tmdbProxyService.searchMovies(query, language));
    }

    @GetMapping("/tmdb/{tmdbId}")
    @RateLimiter(name = "limit")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    public ResponseObject<JsonNode> getTmdbMovie(
            @PathVariable Long tmdbId,
            @RequestParam(defaultValue = "vi-VN") String language) {
        return ResponseObject.success(tmdbProxyService.getMovie(tmdbId, language));
    }

    @PostMapping("")
    @RateLimiter(name = "limit")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    public ResponseObject<MovieResponse> create(@Valid @RequestBody MovieRequest m) {
        return ResponseObject.created(movieService.create(m));
    }

    @PutMapping("/{id}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    public ResponseObject<MovieResponse> update(@PathVariable Long id, @Valid @RequestBody MovieRequest m) {
        return ResponseObject.success(movieService.update(id, m));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    public ResponseObject<Void> delete(@PathVariable Long id) {
        movieService.delete(id);
        return ResponseObject.deleted();
    }

}
