    package com.dawn.catalog.internal.impl;

    import com.dawn.catalog.dto.request.MovieRequest;
    import com.dawn.catalog.dto.response.MovieResponse;
    import com.dawn.catalog.helper.MovieMappingHelper;
    import com.dawn.catalog.internal.MovieService;
    import com.dawn.catalog.model.Genre;
    import com.dawn.catalog.model.Movie;
    import com.dawn.catalog.repository.GenreRepository;
    import com.dawn.catalog.repository.MovieRepository;
    import com.dawn.common.core.constant.ErrorCode;
    import com.dawn.common.core.dto.response.ResponsePage;
    import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
    import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
    import com.dawn.common.core.service.AuditLogService;
    import lombok.RequiredArgsConstructor;
    import lombok.extern.slf4j.Slf4j;
    import org.springframework.cache.annotation.CacheEvict;
    import org.springframework.cache.annotation.CachePut;
    import org.springframework.cache.annotation.Cacheable;
    import org.springframework.cache.annotation.Caching;
    import org.springframework.data.domain.Pageable;
    import org.springframework.stereotype.Service;
    import org.springframework.transaction.annotation.Transactional;

    import java.util.HashSet;
    import java.util.List;
    import java.util.Map;
    import java.util.Optional;
    import java.util.Set;
    import java.util.stream.Collectors;

    @Service
    @RequiredArgsConstructor
    @Slf4j
    public class MovieServiceImpl implements MovieService {
        public static final String CACHE_INFO = "movie_info";
        public static final String CACHE_LIST = "movie_list";
        private final MovieRepository movieRepository;
        private final GenreRepository genreRepository;
        private final AuditLogService auditLogService;


        @Override
        @Transactional(readOnly = true)
        @Cacheable(value = CACHE_LIST, key = "T(java.util.Objects).hash(#m) + '-'+ #pageable.pageNumber + '-'+ #pageable.pageSize")
        public ResponsePage<MovieResponse> findAll(MovieRequest m, Pageable pageable) {
            return ResponsePage.of(movieRepository
                    .findAllWithFilter(m, pageable)
                    .map(MovieMappingHelper::map));
        }

        @Override
        @Transactional(readOnly = true)
        public List<MovieResponse> findAllByIds(List<Long> ids) {
            if (ids == null || ids.isEmpty()) return List.of();
            log.info("Batch fetching {} movies", ids.size());
            return movieRepository.findByIdIn(ids)
                    .stream()
                    .map(MovieMappingHelper::map)
                    .toList();
        }

        @Override
        @Transactional(readOnly = true)
        @Cacheable(value = CACHE_INFO, key = "#id")
        public MovieResponse findById(Long id) {
            return movieRepository
                    .findByIdAndIsActiveTrue(id)
                    .map(MovieMappingHelper::map)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MOVIE_NOT_FOUND.format()));
        }

        @Override
        @Transactional(readOnly = true)
        @Cacheable(value = CACHE_INFO, key = "'filmId:' + #id")
        public MovieResponse findByMovieId(String id) {
            return movieRepository
                    .findByFilmIdAndIsActiveTrue(id)
                    .map(MovieMappingHelper::map)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MOVIE_NOT_FOUND.format()));
        }

        @Override
        @Transactional
        @Caching(
                put = {@CachePut(value = CACHE_INFO, key = "#result.id")},
                evict = {@CacheEvict(value = CACHE_LIST, allEntries = true)}
        )
        public MovieResponse create(MovieRequest m) {
            Optional<Movie> existing = movieRepository.findByFilmId(String.valueOf(m.getFilmId()));
            Movie existingMovie = existing.orElse(null);
            if (existingMovie != null && existingMovie.getIsActive()) {
                throw new ResourceAlreadyExistedException(ErrorCode.MOVIE_EXISTED.format());
            }
            Set<Genre> genres = getOrCreateGenres(m.getGenres());
            Movie movie;
            if (existingMovie != null) {
                // Reactivate soft-deleted movie with the same filmId; created_at is preserved
                movie = existingMovie;
                movie.setTitle(m.getTitle());
                movie.setOriginalTitle(m.getOriginalTitle());
                movie.setPoster(m.getPoster());
                movie.setBackdrop(m.getBackdrop());
                movie.setOverview(m.getOverview());
                movie.setDuration(m.getDuration());
                movie.setReleaseDate(m.getReleaseDate());
                movie.setImdbId(m.getImdbId());
                movie.setFilmId(m.getFilmId());
                movie.setLanguage(m.getLanguage());
                movie.setCountry(m.getCountry());
                movie.setIsActive(true);
                movie.setGenres(genres);
                auditLogService.record("MOVIE_REACTIVATED", "MOVIE", movie.getId().toString(), null,
                        "INACTIVE", "ACTIVE", "filmId=" + m.getFilmId(),
                        "SUCCESS", AuditLogService.clientIp(), null, null);
                log.info("Movie reactivated: filmId={}", m.getFilmId());
            } else {
                movie = MovieMappingHelper.map(m);
                movie.setGenres(genres);
            }
            return MovieMappingHelper.map(movieRepository.save(movie));
        }

        @Override
        @Transactional
        @Caching(evict = {
                @CacheEvict(value = CACHE_INFO, allEntries = true),
                @CacheEvict(value = CACHE_LIST, allEntries = true),
        })
        public MovieResponse update(Long id, MovieRequest movieDetails) {

            Movie movie = movieRepository
                    .findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MOVIE_NOT_FOUND.format()));

            Set<Genre> genres = getOrCreateGenres(movieDetails.getGenres());

            movie.setTitle(movieDetails.getTitle());
            movie.setOriginalTitle(movieDetails.getOriginalTitle());
            movie.setPoster(movieDetails.getPoster());
            movie.setBackdrop(movieDetails.getBackdrop());
            movie.setOverview(movieDetails.getOverview());
            movie.setDuration(movieDetails.getDuration());
            movie.setGenres(genres);
            movie.setReleaseDate(movieDetails.getReleaseDate());
            movie.setLanguage(movieDetails.getLanguage());
            movie.setCountry(movieDetails.getCountry());
            movie.setFilmId(movieDetails.getFilmId());
            movie.setImdbId(movieDetails.getImdbId());
            return MovieMappingHelper.map(movieRepository.save(movie));

        }

        @Override
        @Transactional
        @Caching(evict = {
                @CacheEvict(value = CACHE_INFO, allEntries = true),
                @CacheEvict(value = CACHE_LIST, allEntries = true)
        })
        public void delete(Long id) {
            Movie movie = movieRepository
                    .findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MOVIE_NOT_FOUND.format()));

            movie.setIsActive(false);
            movieRepository.save(movie);
        }

        private Set<Genre> getOrCreateGenres(Set<String> genreNames) {
            if (genreNames == null || genreNames.isEmpty()) {
                return new HashSet<>();
            }
            List<Genre> existedGenres = genreRepository.findAll();

            Map<String, Genre> existingNames = existedGenres
                    .stream()
                    .collect(Collectors
                            .toMap(Genre::getName, g -> g));

            Set<Genre> result = new HashSet<>();
            for (String name : genreNames) {
                Genre genre = existingNames.get(name);
                if (genre == null) {
                    genre = genreRepository.save(Genre.builder().name(name).build());
                }
                result.add(genre);
            }
            return result;
        }
    }
