package com.dawn.report.service.impl;

import java.time.Clock;

import com.dawn.report.dto.request.DashboardFilterRequest;
import com.dawn.report.dto.response.*;
import com.dawn.report.repository.DashboardExtendedRepository;
import com.dawn.report.repository.DashboardRepository;
import com.dawn.report.service.DashboardService;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.InternalServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardServiceImpl implements DashboardService {
    private final DashboardRepository dashboardRepository;
    private final DashboardExtendedRepository extendedRepository;
    private final Clock clock;
    private final ObjectProvider<DashboardService> dashboardServiceProvider;

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse getSummary(DashboardFilterRequest req) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            DashboardService cachedQueries = dashboardServiceProvider.getObject();
            CompletableFuture<MetricsResponse> metrics = CompletableFuture.supplyAsync(() -> cachedQueries.getMetrics(req), executor);
            CompletableFuture<List<RevenuePointResponse>> revenue = CompletableFuture.supplyAsync(() -> cachedQueries.getRevenueOverTime(req), executor);
            CompletableFuture<List<TopMovieResponse>> topMovie = CompletableFuture.supplyAsync(() -> cachedQueries.getTopMovies(req), executor);
            CompletableFuture<List<TopTheaterResponse>> topTheater = CompletableFuture.supplyAsync(() -> cachedQueries.getTopTheaters(req), executor);
            CompletableFuture<List<PaymentDistribution>> paymentDistribution = CompletableFuture.supplyAsync(() -> cachedQueries.getPaymentDistribution(req), executor);

            CompletableFuture.allOf(metrics, revenue, topMovie, topTheater, paymentDistribution).get();

            return DashboardResponse
                    .builder()
                    .metrics(metrics.get())
                    .revenues(revenue.get())
                    .movies(topMovie.get())
                    .theaters(topTheater.get())
                    .payments(paymentDistribution.get())
                    .build();
        } catch (ExecutionException e) {
            log.error("Error in dashboard: {}", e.getMessage(), e);
            throw new InternalServiceException(ErrorCode.DASHBOARD_CAN_NOT_GET_DATA.format(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Error in dashboard: {}", e.getMessage(), e);
            throw new InternalServiceException(ErrorCode.DASHBOARD_CAN_NOT_GET_DATA.format(), e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = Constants.CACHE_DASHBOARD_METRICS, key = "#req.movieId + ':' + #req.theaterId + ':' + #req.startDate + ':' + #req.endDate")
    public MetricsResponse getMetrics(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);

        Double totalRevenue = dashboardRepository.getTotalRevenueFromRollup(start, end, req.getMovieId(), req.getTheaterId());
        Long ticketSold = dashboardRepository.getTicketsSold(start, end, req.getMovieId(), req.getTheaterId());
        Long activeTheaters = dashboardRepository.getActiveTheaters(start, end, req.getMovieId(), req.getTheaterId());
        Double seatUtilization = dashboardRepository.getSeatUtilization(start, end, req.getTheaterId());

        return MetricsResponse
                .builder()
                .totalRevenue(totalRevenue)
                .ticketsSold(ticketSold)
                .activeTheaters(activeTheaters)
                .seatUtilization(seatUtilization)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = Constants.CACHE_DASHBOARD_REVENUE, key = "#req.movieId + ':' + #req.theaterId + ':' + #req.startDate + ':' + #req.endDate")
    public List<RevenuePointResponse> getRevenueOverTime(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);

        return dashboardRepository.getRevenueOverTime(start, end, req.getTheaterId());
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = Constants.CACHE_DASHBOARD_TOP_MOVIES, key = "#req.movieId + ':' + #req.theaterId + ':' + #req.startDate + ':' + #req.endDate")
    public List<TopMovieResponse> getTopMovies(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);

        return dashboardRepository.getTopMovies(start, end);

    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = Constants.CACHE_DASHBOARD_TOP_THEATERS, key = "#req.movieId + ':' + #req.theaterId + ':' + #req.startDate + ':' + #req.endDate")
    public List<TopTheaterResponse> getTopTheaters(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);

        return dashboardRepository.getTopTheaters(start, end);

    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = Constants.CACHE_DASHBOARD_PAYMENT_DISTRIBUTION, key = "#req.movieId + ':' + #req.theaterId + ':' + #req.startDate + ':' + #req.endDate")
    public List<PaymentDistribution> getPaymentDistribution(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);

        return dashboardRepository.getPaymentDistribution(start, end);

    }

    @Override
    @Transactional(readOnly = true)
    public DashboardExtendedResponse getExtended(DashboardFilterRequest req) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);
        Long movieId = req.getMovieId();
        Long theaterId = req.getTheaterId();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var channels = CompletableFuture.supplyAsync(() -> extendedRepository.getChannelBreakdown(start, end, movieId, theaterId), executor);
            var statuses = CompletableFuture.supplyAsync(() -> extendedRepository.getPaymentStatusFunnel(start, end, movieId, theaterId), executor);
            var ticketCombo = CompletableFuture.supplyAsync(() -> extendedRepository.getTicketVsComboOverTime(start, end, movieId, theaterId), executor);
            var topCombos = CompletableFuture.supplyAsync(() -> extendedRepository.getTopCombos(start, end, movieId, theaterId), executor);
            var peakHours = CompletableFuture.supplyAsync(() -> extendedRepository.getPeakHourHeatmap(start, end, movieId, theaterId), executor);
            var genres = CompletableFuture.supplyAsync(() -> extendedRepository.getGenreRevenue(start, end, movieId, theaterId), executor);
            var seatTypes = CompletableFuture.supplyAsync(() -> extendedRepository.getSeatTypeMix(start, end, movieId, theaterId), executor);
            var cashflow = CompletableFuture.supplyAsync(() -> extendedRepository.getCashflowTrend(start, end), executor);

            CompletableFuture.allOf(channels, statuses, ticketCombo, topCombos, peakHours, genres, seatTypes, cashflow).get();

            return DashboardExtendedResponse.builder()
                    .channels(channels.get())
                    .paymentStatuses(statuses.get())
                    .ticketVsCombo(ticketCombo.get())
                    .topCombos(topCombos.get())
                    .peakHours(peakHours.get())
                    .genreRevenues(genres.get())
                    .seatTypes(seatTypes.get())
                    .cashflowTrend(cashflow.get())
                    .build();
        } catch (ExecutionException e) {
            log.error("Error in extended dashboard: {}", e.getMessage(), e);
            throw new InternalServiceException(ErrorCode.DASHBOARD_CAN_NOT_GET_DATA.format(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Error in extended dashboard: {}", e.getMessage(), e);
            throw new InternalServiceException(ErrorCode.DASHBOARD_CAN_NOT_GET_DATA.format(), e);
        }
    }

}
