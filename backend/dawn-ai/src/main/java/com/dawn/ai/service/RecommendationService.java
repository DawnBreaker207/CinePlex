package com.dawn.ai.service;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.report.api.ReportingModuleApi;
import com.dawn.report.dto.request.DashboardFilterRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// Rule-based recommendations (no LLM): hot titles + genre affinity + freshness.
@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private static final int CATALOG_PAGE_SIZE = 200;
    private static final int MAX_CATALOG_PAGES = 5;
    private static final int HISTORY_PAGE_SIZE = 50;
    private static final int HOT_LIST_DAYS = 30;
    private static final int FRESH_DAYS = 60;
    private static final int HOT_BASE_SCORE = 50;
    private static final int HOT_STEP = 10;
    private static final int GENRE_WEIGHT = 5;
    private static final int FRESH_BONUS = 10;
    private static final int DEFAULT_LIMIT = 5;
    private static final int MAX_LIMIT = 20;

    private final CatalogModuleApi catalogApi;
    private final ReportingModuleApi reportingApi;
    private final BookingModuleApi bookingApi;
    private final Clock clock;

    public List<MovieResponse> recommend(Long userId, Integer limit) {
        int take = (limit == null || limit < 1) ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<MovieResponse> catalog = loadActiveCatalog();
        if (catalog.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        Map<String, Integer> hotRank = hotRank(today);
        History history = userId == null ? History.empty() : loadHistory(userId, catalog);
        return catalog.stream()
                .filter(m -> m.getId() != null && !history.watchedIds().contains(m.getId()))
                .filter(m -> !history.watchedTitles().contains(norm(m.getTitle())))
                .map(m -> Map.entry(m, score(m, hotRank, history.genres(), today)))
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(take)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<MovieResponse> loadActiveCatalog() {
        List<MovieResponse> all = new ArrayList<>();
        for (int page = 0; page < MAX_CATALOG_PAGES; page++) {
            ResponsePage<MovieResponse> res = catalogApi.findAllMovies(PageRequest.of(page, CATALOG_PAGE_SIZE));
            if (res == null || res.getContent() == null || res.getContent().isEmpty()) {
                break;
            }
            res.getContent().stream()
                    .filter(m -> Boolean.TRUE.equals(m.getIsActive()))
                    .forEach(all::add);
            if (res.getContent().size() < CATALOG_PAGE_SIZE) {
                break;
            }
        }
        return all;
    }

    private int score(MovieResponse m, Map<String, Integer> hotRank, Map<String, Long> genres, LocalDate today) {
        int score = 0;
        Integer rank = hotRank.get(norm(m.getTitle()));
        if (rank != null) {
            score += Math.max(0, HOT_BASE_SCORE - rank * HOT_STEP);
        }
        if (m.getGenres() != null) {
            for (String g : m.getGenres()) {
                score += genres.getOrDefault(g, 0L) * GENRE_WEIGHT;
            }
        }
        if (m.getReleaseDate() != null && !m.getReleaseDate().isBefore(today.minusDays(FRESH_DAYS))) {
            score += FRESH_BONUS;
        }
        return score;
    }

    private Map<String, Integer> hotRank(LocalDate today) {
        try {
            List<String> names = reportingApi.getTopMovies(DashboardFilterRequest.builder()
                            .startDate(today.minusDays(HOT_LIST_DAYS))
                            .endDate(today)
                            .build()).stream()
                    .map(t -> norm(t.getMovieName()))
                    .toList();
            Map<String, Integer> rank = new HashMap<>();
            for (int i = 0; i < names.size(); i++) {
                rank.putIfAbsent(names.get(i), i);
            }
            return rank;
        } catch (RuntimeException e) {
            log.warn("Top-movies unavailable, recommending without hot score", e);
            return Map.of();
        }
    }

    private History loadHistory(Long userId, List<MovieResponse> catalog) {
        try {
            Map<String, MovieResponse> byTitle = new HashMap<>();
            for (MovieResponse m : catalog) {
                byTitle.putIfAbsent(norm(m.getTitle()), m);
            }
            ReservationUserRequest req = new ReservationUserRequest();
            req.setUserId(userId);
            Set<Long> watchedIds = new HashSet<>();
            Set<String> watchedTitles = new HashSet<>();
            Map<String, Long> genres = new HashMap<>();
            bookingApi.findReservationHistory(req, Pageable.ofSize(HISTORY_PAGE_SIZE)).getContent().stream()
                    .map(h -> byTitle.get(norm(h.getMovieTitle())))
                    .filter(m -> m != null)
                    .forEach(m -> {
                        if (m.getId() != null) {
                            watchedIds.add(m.getId());
                        } else {
                            watchedTitles.add(norm(m.getTitle()));
                        }
                        if (m.getGenres() != null) {
                            for (String g : m.getGenres()) {
                                genres.merge(g, 1L, Long::sum);
                            }
                        }
                    });
            return new History(watchedIds, watchedTitles, genres);
        } catch (RuntimeException e) {
            log.warn("Booking history unavailable for user {}, recommending without affinity", userId, e);
            return History.empty();
        }
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private record History(Set<Long> watchedIds, Set<String> watchedTitles, Map<String, Long> genres) {
        static History empty() {
            return new History(Set.of(), Set.of(), Map.of());
        }
    }
}
