package com.dawn.cinema.service;

import com.dawn.cinema.dto.request.ShowtimeFilterRequest;
import com.dawn.cinema.dto.request.ShowtimeRequest;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface ShowtimeService {


    List<ShowtimeResponse> getByDate(LocalDate date);

    List<ShowtimeResponse> findAllByIds(List<Long> ids);

    ResponsePage<ShowtimeResponse> getByMovie(Long movieId, Pageable pageable);

    ResponsePage<ShowtimeResponse> getByMovie(Long movieId, boolean includePast, Pageable pageable);

    ResponsePage<ShowtimeResponse> getByTheater(ShowtimeFilterRequest req, Pageable pageable);

    List<ShowtimeResponse> getAvailableShowtime(LocalDate date);

    List<ShowtimeResponse> getAvailableShowtimeForMovie(Long movieId, LocalDate date);

    ShowtimeResponse getById(Long id);

    ShowtimeResponse add(ShowtimeRequest showtime);

    ShowtimeResponse cancelShowtime(Long id, String reason);

    ShowtimeResponse update(Long id, ShowtimeRequest showtimeDetails);

    void delete(Long id);

}
