package com.dawn.booking.service.impl;

import com.dawn.booking.dto.request.ReservationFilterRequest;
import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.booking.dto.response.ReservationDetailResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.dto.response.UserReservationResponse;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationQueryServiceImpl implements ReservationQueryService {

    private final ReservationRepository reservationRepository;
    private final ReservationRedisService reservationRedisService;
    private final ReservationViewAssembler assembler;
    private final Clock clock;

    @Override
    public ResponsePage<ReservationResponse> findAll(ReservationFilterRequest req, Pageable pageable) {
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : LocalDate.now(clock);
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : end.minusDays(Constants.DEFAULT_DASHBOARD_DAYS);
        // Day boundaries in the cinema's zone, not the server's.
        Instant from = start.atStartOfDay(clock.getZone()).toInstant();
        Instant to = end.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        Sort sort = "oldest".equalsIgnoreCase(req.getSortBy())
                ? Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
        return assembler.toAdminPage(reservationRepository.findAllWithFilter(req, from, to, sorted));
    }

    @Override
    public ReservationResponse findByCode(String reservationCode) {
        return assembler.toResponse(require(reservationCode));
    }

    @Override
    public Optional<ReservationDetailResponse> findDetailByCode(String reservationCode) {
        return reservationRepository.findByReservationCode(reservationCode)
                .map(r -> ReservationDetailResponse.builder()
                        .reservationCode(r.getReservationCode())
                        .userId(r.getUserId())
                        .showtimeId(r.getShowtimeId())
                        .reservationStatus(r.getReservationStatus())
                        .totalAmount(r.getTotalAmount())
                        .originalAmount(r.getOriginalAmount())
                        .discountAmount(r.getDiscountAmount())
                        .voucherCode(r.getVoucherCode())
                        .isPaid(r.getReservationStatus() == ReservationStatus.CONFIRMED
                                || r.getReservationStatus() == ReservationStatus.REFUNDED)
                        .createdAt(r.getCreatedAt())
                        .updatedAt(r.getUpdatedAt())
                        .build());
    }

    @Override
    public ResponsePage<UserReservationResponse> findByUser(ReservationUserRequest request, Pageable pageable) {
        ReservationStatus status = request.getStatus() != null ? request.getStatus() : ReservationStatus.CONFIRMED;
        return assembler.toCustomerPage(reservationRepository
                .findAllByUserIdAndReservationStatusOrderByCreatedAtDesc(request.getUserId(), status, pageable));
    }

    @Override
    public void assertOwnedBy(String reservationCode, Long userId) {
        Long owner = holdOwner(reservationCode)
                .or(() -> reservationRepository.findByReservationCode(reservationCode).map(Reservation::getUserId))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        if (!Objects.equals(owner, userId)) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_FORBIDDEN);
        }
    }

    private Optional<Long> holdOwner(String reservationCode) {
        Map<Object, Object> hold = reservationRedisService.getReservationData(reservationCode);
        if (hold == null || hold.isEmpty()) {
            return Optional.empty();
        }
        Object userId = hold.get(Constants.REDIS_USER_ID);
        return Optional.ofNullable(userId).map(Object::toString).map(Long::valueOf);
    }

    private Reservation require(String reservationCode) {
        return reservationRepository.findByReservationCode(reservationCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
    }
}
