package com.dawn.catalog.repository;

import com.dawn.catalog.dto.request.MovieRequest;
import com.dawn.catalog.model.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;


@Repository
public interface MovieRepository extends JpaRepository<Movie, Long> {
    @Query(value = """
            SELECT m.id, m.title, m.original_title, m.poster, m.backdrop, m.overview,
                   m.duration, m.release_date, m.language, m.country, m.trailer_url,
                   m.imdb_id, m.film_id, m.age_rating, m.is_active, m.created_at, m.updated_at
            FROM movie AS m
            WHERE
                (:#{#movie.title} IS NULL OR m.title LIKE CONCAT ('%' , :#{#movie.title}, '%'))
                AND (:#{#movie.duration} IS NULL OR m.duration  = :#{#movie.duration})
                AND (:#{#movie.releaseDate} IS NULL OR m.release_date = :#{#movie.releaseDate})
                AND m.is_active = true
            """, countQuery = """
            SELECT COUNT(*)
            FROM movie AS m
            WHERE
                (:#{#movie.title} IS NULL OR m.title LIKE CONCAT ('%' , :#{#movie.title}, '%'))
                AND (:#{#movie.duration} IS NULL OR m.duration = :#{#movie.duration})
                AND (:#{#movie.releaseDate} IS NULL OR m.release_date = :#{#movie.releaseDate})
                AND m.is_active = true
            """, nativeQuery = true)
    Page<Movie> findAllWithFilter(@Param("movie") MovieRequest movie, Pageable pageable);

    Optional<Movie> findByFilmId(String filmId);

    Optional<Movie> findByIdAndIsActiveTrue(Long id);

    Optional<Movie> findByFilmIdAndIsActiveTrue(String filmId);

    List<Movie> findByIdIn(List<Long> ids);
}
