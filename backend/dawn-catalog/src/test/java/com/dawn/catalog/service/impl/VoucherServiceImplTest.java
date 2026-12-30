package com.dawn.catalog.service.impl;

import com.dawn.catalog.constant.DiscountType;
import com.dawn.catalog.dto.request.VoucherRequest;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.catalog.helper.VoucherIssuanceHelper;
import com.dawn.catalog.model.Campaign;
import com.dawn.catalog.model.UserVoucher;
import com.dawn.catalog.model.Voucher;
import com.dawn.catalog.repository.CampaignRepository;
import com.dawn.catalog.repository.UserVoucherRepository;
import com.dawn.catalog.repository.VoucherRepository;
import com.dawn.catalog.service.VoucherService;
import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.constant.UserVoucherStatus;
import com.dawn.common.core.constant.VoucherStatus;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.service.PermissionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("VoucherServiceImpl")
class VoucherServiceImplTest {

    @Mock
    VoucherRepository voucherRepository;

    @Mock
    UserVoucherRepository userVoucherRepository;

    @Mock
    CampaignRepository campaignRepository;

    @Mock
    PermissionService permissionService;

    @org.mockito.Spy
    Clock clock = Clock.systemUTC();

    VoucherServiceImpl service;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        VoucherQueryService queryService = new VoucherQueryService(voucherRepository, userVoucherRepository, clock);
        VoucherIssuanceHelper issuanceHelper = new VoucherIssuanceHelper(voucherRepository, userVoucherRepository, clock);
        service = new VoucherServiceImpl(
                voucherRepository, userVoucherRepository, campaignRepository, clock, permissionService, queryService, issuanceHelper);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private static void login(long id) {
        AuthenticatedUser user = new AuthenticatedUser() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public String getUsername() {
                return "admin" + id;
            }
        };
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private Voucher createVoucher(VoucherStatus status, DiscountType type, BigDecimal value,
                                   BigDecimal maxDiscount, BigDecimal minOrder,
                                   int total, int used, Instant start, Instant end) {
        return Voucher.builder()
                .id(1L)
                .name("Test Voucher")
                .code("TEST10")
                .status(status)
                .discountType(type)
                .discountValue(value)
                .maxDiscountAmount(maxDiscount)
                .minOrderValue(minOrder)
                .quantityTotal(total)
                .quantityUsed(used)
                .startAt(start)
                .endAt(end)
                .maxPerUser(1)
                .build();
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("public listing excludes archived and pending approval vouchers")
        void publicListing_hidesNonPublicStatuses() {
            Pageable pageable = PageRequest.of(0, 10);
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.PERCENT,
                    BigDecimal.TEN, null, BigDecimal.ZERO, 10, 0,
                    Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByStatusNotIn(
                    List.of(VoucherStatus.ARCHIVED, VoucherStatus.PENDING_APPROVAL), pageable))
                    .thenReturn(new PageImpl<>(List.of(voucher), pageable, 1));

            var result = service.getAll(pageable, false);

            assertThat(result.getContent()).hasSize(1);
            verify(voucherRepository, never()).findAll(pageable);
        }

        @Test
        @DisplayName("management listing includes all voucher statuses")
        void managementListing_includesHiddenStatuses() {
            Pageable pageable = PageRequest.of(0, 10);
            when(voucherRepository.findAll(pageable))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));

            assertThat(service.getAll(pageable, true).getContent()).isEmpty();
            verify(voucherRepository).findAll(pageable);
        }
    }


    @Nested
    @DisplayName("findByCode")
    class FindByCode {

        @Test
        @DisplayName("found → return DTO")
        void findByCode_found_shouldReturnDTO() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    BigDecimal.TEN, null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            var result = service.findByCode("TEST10");

            assertThat(result.getCode()).isEqualTo("TEST10");
            assertThat(result.getDiscountValue()).isEqualByComparingTo(BigDecimal.TEN);
        }

        @Test
        @DisplayName("not found → throw ResourceNotFoundException")
        void findByCode_notFound_shouldThrow() {
            when(voucherRepository.findByCode("INVALID")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findByCode("INVALID"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }


    @Nested
    @DisplayName("calculate")
    class Calculate {

        @Test
        @DisplayName("FIXED discount → correct discount amount")
        void calculate_fixedDiscount_shouldReturnCorrectAmount() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("20000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            VoucherCalculation result = service.calculate("TEST10", new BigDecimal("100000"), 1L);

            assertThat(result.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("20000"));
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("80000"));
        }

        @Test
        @DisplayName("PERCENT discount → correct % discount")
        void calculate_percentDiscount_shouldReturnCorrectPercent() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.PERCENT,
                    new BigDecimal("10"), new BigDecimal("50000"), BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            VoucherCalculation result = service.calculate("TEST10", new BigDecimal("100000"), 1L);

            assertThat(result.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("10000"));
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("90000"));
        }

        @Test
        @DisplayName("PERCENT exceeds max_discount_amount → capped by max")
        void calculate_percentExceedsMax_shouldCapAtMax() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.PERCENT,
                    new BigDecimal("50"), new BigDecimal("30000"), BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            VoucherCalculation result = service.calculate("TEST10", new BigDecimal("100000"), 1L);

            assertThat(result.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("30000"));
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("70000"));
        }

        @Test
        @DisplayName("min_order_value not met → throw")
        void calculate_belowMinOrder_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("10000"), null, new BigDecimal("50000"),
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.calculate("TEST10", new BigDecimal("30000"), 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }

        @Test
        @DisplayName("voucher expired → throw")
        void calculate_expired_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.EXPIRED, DiscountType.FIXED,
                    new BigDecimal("10000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(2, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.calculate("TEST10", new BigDecimal("50000"), 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }

        @Test
        @DisplayName("voucher out of quantity → throw")
        void calculate_exhausted_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("10000"), null, BigDecimal.ZERO,
                    100, 100, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.calculate("TEST10", new BigDecimal("50000"), 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }

        @Test
        @DisplayName("exhausted stock remains usable from the user's claimed wallet")
        void calculate_exhaustedWithClaim_shouldSucceed() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("10000"), null, BigDecimal.ZERO,
                    100, 100, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    1L, "TEST10", UserVoucherStatus.AVAILABLE))
                    .thenReturn(Optional.of(UserVoucher.builder()
                            .userId(1L).voucherId(1L).code("TEST10")
                            .status(UserVoucherStatus.AVAILABLE)
                            .claimedAt(Instant.now()).expiredAt(Instant.now().plus(1, ChronoUnit.DAYS))
                            .build()));

            VoucherCalculation result = service.calculate("TEST10", new BigDecimal("50000"), 1L);

            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("40000"));
        }
    }


    @Nested
    @DisplayName("tryRedeem")
    class UseVoucher {

        @Test
        @DisplayName("wallet hit → UserVoucher status = USED, no stock decrement")
        void useVoucher_success_shouldUpdateCountAndStatus() {
            UserVoucher uv = UserVoucher.builder()
                    .id(1L).userId(1L).voucherId(1L).code("TEST10")
                    .status(UserVoucherStatus.AVAILABLE)
                    .claimedAt(Instant.now())
                    .expiredAt(Instant.now().plus(1, ChronoUnit.DAYS))
                    .build();
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(
                    createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED, BigDecimal.TEN, null, BigDecimal.ZERO,
                            100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS))));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    eq(1L), eq("TEST10"), eq(UserVoucherStatus.AVAILABLE)))
                    .thenReturn(Optional.of(uv));

            boolean ok = service.tryRedeem("TEST10", 1L, "RES-001");

            assertThat(ok).isTrue();
            verify(userVoucherRepository).save(uv);
            assertThat(uv.getStatus()).isEqualTo(UserVoucherStatus.USED);
            assertThat(uv.getReservationId()).isEqualTo("RES-001");
        }

        @Test
        @DisplayName("public code exhausted → returns false")
        void useVoucher_exhausted_shouldThrow() {
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(
                    createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED, BigDecimal.TEN, null, BigDecimal.ZERO,
                            100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS))));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    eq(1L), eq("TEST10"), eq(UserVoucherStatus.AVAILABLE)))
                    .thenReturn(Optional.empty());
            when(voucherRepository.useVoucher(eq("TEST10"), any())).thenReturn(0);

            boolean ok = service.tryRedeem("TEST10", 1L, "RES-001");

            assertThat(ok).isFalse();
        }

        @Test
        @DisplayName("public code active → returns true")
        void useVoucher_inactive_shouldThrow() {
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(
                    createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED, BigDecimal.TEN, null, BigDecimal.ZERO,
                            100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS))));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    eq(1L), eq("TEST10"), eq(UserVoucherStatus.AVAILABLE)))
                    .thenReturn(Optional.empty());
            when(voucherRepository.useVoucher(eq("TEST10"), any())).thenReturn(1);

            boolean ok = service.tryRedeem("TEST10", 1L, "RES-001");

            assertThat(ok).isTrue();
        }

        @Test
        @DisplayName("public code enforces max_per_user across prior redemptions")
        void useVoucher_publicLimitReached_shouldNotTakeStock() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED, BigDecimal.TEN,
                    null, BigDecimal.ZERO, 100, 0,
                    Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setMaxPerUser(1);
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    1L, "TEST10", UserVoucherStatus.AVAILABLE)).thenReturn(Optional.empty());
            when(userVoucherRepository.countByUserIdAndVoucherIdAndClaimedFalseAndStatus(
                    1L, 1L, UserVoucherStatus.USED)).thenReturn(1L);

            assertThat(service.tryRedeem("TEST10", 1L, "RES-002")).isFalse();
            verify(voucherRepository, never()).useVoucher(anyString(), any());
        }

        @Test
        @DisplayName("public redemption is tracked for per-user limits")
        void useVoucher_publicCode_shouldPersistRedemption() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED, BigDecimal.TEN,
                    null, BigDecimal.ZERO, 100, 0,
                    Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    1L, "TEST10", UserVoucherStatus.AVAILABLE)).thenReturn(Optional.empty());
            when(voucherRepository.useVoucher(eq("TEST10"), any())).thenReturn(1);

            assertThat(service.tryRedeem("TEST10", 1L, "RES-001")).isTrue();

            ArgumentCaptor<UserVoucher> captor = ArgumentCaptor.forClass(UserVoucher.class);
            verify(userVoucherRepository).save(captor.capture());
            assertThat(captor.getValue().isClaimed()).isFalse();
            assertThat(captor.getValue().getStatus()).isEqualTo(UserVoucherStatus.USED);
            assertThat(captor.getValue().getReservationId()).isEqualTo("RES-001");
        }
    }


    @Nested
    @DisplayName("releaseRedemption")
    class ReleaseVoucher {

        @Test
        @DisplayName("public redemption → release stock count")
        void releaseVoucher_success_shouldReleaseCount() {
            when(userVoucherRepository.findFirstByUserIdAndCodeAndReservationIdAndStatus(
                    1L, "TEST10", "RES-001", UserVoucherStatus.USED))
                    .thenReturn(Optional.empty());

            service.releaseRedemption("TEST10", 1L, "RES-001");

            verify(voucherRepository).releaseVoucher(eq("TEST10"), any());
        }
    }


    @Nested
    @DisplayName("claimVoucher")
    class ClaimVoucher {

        @Test
        @DisplayName("success → create UserVoucher AVAILABLE")
        void claimVoucher_success_shouldCreateUserVoucher() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    BigDecimal.TEN, null, BigDecimal.ZERO,
                    100, 10, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.countByUserIdAndVoucherIdAndClaimedTrue(1L, 1L))
                    .thenReturn(0L);
            when(voucherRepository.useVoucher(anyString(), any())).thenReturn(1);

            var result = service.claimVoucher("TEST10", 1L);

            assertThat(result.getCode()).isEqualTo("TEST10");
            assertThat(result.getStatus()).isEqualTo(UserVoucherStatus.AVAILABLE);
            assertThat(result.getUserId()).isEqualTo(1L);
            verify(userVoucherRepository).save(any(UserVoucher.class));
        }

        @Test
        @DisplayName("already reached max_per_user → throw")
        void claimVoucher_exceedsMaxPerUser_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    BigDecimal.TEN, null, BigDecimal.ZERO,
                    100, 10, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setMaxPerUser(2);
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.countByUserIdAndVoucherIdAndClaimedTrue(1L, 1L))
                    .thenReturn(2L);

            assertThatThrownBy(() -> service.claimVoucher("TEST10", 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }

        @Test
        @DisplayName("voucher EXPIRED → throw")
        void claimVoucher_expired_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.EXPIRED, DiscountType.FIXED,
                    BigDecimal.TEN, null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(2, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.claimVoucher("TEST10", 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }

        @Test
        @DisplayName("voucher out of stock → throw")
        void claimVoucher_outOfStock_shouldThrow() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    BigDecimal.TEN, null, BigDecimal.ZERO,
                    100, 100, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCodeForUpdate("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.claimVoucher("TEST10", 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }
    }


    @Nested
    @DisplayName("getUserVouchers")
    class GetUserVouchers {

        @Test
        @DisplayName("user has vouchers → return list")
        void getUserVouchers_hasVouchers_shouldReturnList() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.PERCENT,
                    new BigDecimal("10"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));

            UserVoucher uv = UserVoucher.builder()
                    .id(1L).userId(1L).voucherId(1L).code("TEST10")
                    .status(UserVoucherStatus.AVAILABLE)
                    .claimedAt(Instant.now())
                    .expiredAt(Instant.now().plus(1, ChronoUnit.DAYS))
                    .build();

            when(userVoucherRepository.findByUserIdAndClaimedTrueOrderByClaimedAtDesc(1L))
                    .thenReturn(List.of(uv));
            when(voucherRepository.findAllById(List.of(1L))).thenReturn(List.of(voucher));

            var results = service.getUserVouchers(1L);

            assertThat(results).hasSize(1);
            assertThat(results.getFirst().getVoucherName()).isEqualTo("Test Voucher");
            assertThat(results.getFirst().getDiscountType()).isEqualTo(DiscountType.PERCENT);
        }

        @Test
        @DisplayName("user has no vouchers → empty list")
        void getUserVouchers_noVouchers_shouldReturnEmpty() {
            when(userVoucherRepository.findByUserIdAndClaimedTrueOrderByClaimedAtDesc(1L))
                    .thenReturn(List.of());

            var results = service.getUserVouchers(1L);

            assertThat(results).isEmpty();
            verifyNoInteractions(voucherRepository);
        }
    }

    @Nested
    @DisplayName("maker-checker (approveVoucher + create/update thresholds)")
    class MakerChecker {

        private VoucherRequest req(VoucherStatus status, DiscountType type, BigDecimal value) {
            VoucherRequest r = new VoucherRequest();
            r.setName("Voucher");
            r.setCode("CHECK");
            r.setQuantityTotal(100);
            r.setDiscountType(type);
            r.setDiscountValue(value);
            r.setMaxDiscountAmount(null);
            r.setMinOrderValue(BigDecimal.ZERO);
            r.setStartAt(Instant.now().minus(1, ChronoUnit.DAYS));
            r.setEndAt(Instant.now().plus(1, ChronoUnit.DAYS));
            r.setCategory(null);
            r.setGroupRef(null);
            r.setConditions(null);
            r.setStatus(status);
            r.setMaxPerUser(1);
            return r;
        }

        @Test
        @DisplayName("create ≤ threshold → ACTIVE, no approval needed")
        void create_smallVoucher_shouldStayActive() {
            login(1L);
            lenient().when(voucherRepository.findByCode("CHECK")).thenReturn(Optional.empty());
            lenient().when(voucherRepository.save(any()))
                    .thenAnswer(inv -> {
                        Voucher v = inv.getArgument(0);
                        v.setId(1L);
                        return v;
                    });

            var result = service.create(req(VoucherStatus.ACTIVE, DiscountType.PERCENT, new BigDecimal("30")));

            assertThat(result.getStatus()).isEqualTo(VoucherStatus.ACTIVE);
            ArgumentCaptor<Voucher> captor = ArgumentCaptor.forClass(Voucher.class);
            verify(voucherRepository).save(captor.capture());
            assertThat(captor.getValue().getCreatedByAdminId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("create above threshold → PENDING_APPROVAL + recorded creator")
        void create_bigVoucher_shouldGoPending() {
            login(7L);
            lenient().when(voucherRepository.findByCode("CHECK")).thenReturn(Optional.empty());
            when(voucherRepository.save(any())).thenAnswer(inv -> {
                Voucher v = inv.getArgument(0);
                v.setId(1L);
                return v;
            });

            var result = service.create(req(VoucherStatus.ACTIVE, DiscountType.PERCENT, new BigDecimal("60")));

            ArgumentCaptor<Voucher> captor = ArgumentCaptor.forClass(Voucher.class);
            verify(voucherRepository).save(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo(VoucherStatus.PENDING_APPROVAL);
            assertThat(captor.getValue().getCreatedByAdminId()).isEqualTo(7L);
            assertThat(result.getStatus()).isEqualTo(VoucherStatus.PENDING_APPROVAL);
        }

        @Test
        @DisplayName("approve by different privileged admin → ACTIVE")
        void approve_notOwnedWithPermission_shouldActivate() {
            login(2L);
            Voucher voucher = createVoucher(VoucherStatus.PENDING_APPROVAL, DiscountType.PERCENT,
                    new BigDecimal("60"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setCreatedByAdminId(1L);
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));
            when(permissionService.hasPermission(2L, PermissionKey.PRICING)).thenReturn(true);
            when(voucherRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = service.approveVoucher(1L);

            assertThat(result.getStatus()).isEqualTo(VoucherStatus.ACTIVE);
            verify(permissionService).hasPermission(2L, PermissionKey.PRICING);
        }

        @Test
        @DisplayName("OWNER may approve a voucher without explicit PRICING permission")
        void approve_owner_shouldActivate() {
            login(9L);
            Voucher voucher = createVoucher(VoucherStatus.PENDING_APPROVAL, DiscountType.PERCENT,
                    new BigDecimal("60"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setCreatedByAdminId(1L);
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));
            when(permissionService.isOwner(9L)).thenReturn(true);
            when(voucherRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = service.approveVoucher(1L);

            assertThat(result.getStatus()).isEqualTo(VoucherStatus.ACTIVE);
            verify(permissionService, never()).hasPermission(any(), any());
        }

        @Test
        @DisplayName("approve without PRICING permission → PermissionDeniedException")
        void approve_noPermission_shouldThrow() {
            login(2L);
            Voucher voucher = createVoucher(VoucherStatus.PENDING_APPROVAL, DiscountType.FIXED,
                    new BigDecimal("800000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setCreatedByAdminId(1L);
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));
            when(permissionService.hasPermission(2L, PermissionKey.PRICING)).thenReturn(false);

            assertThatThrownBy(() -> service.approveVoucher(1L))
                    .isInstanceOf(PermissionDeniedException.class);
            verify(voucherRepository, never()).save(any());
        }

        @Test
        @DisplayName("approve own voucher → PermissionDeniedException (maker ≠ checker)")
        void approve_ownVoucher_shouldThrow() {
            login(2L);
            Voucher voucher = createVoucher(VoucherStatus.PENDING_APPROVAL, DiscountType.FIXED,
                    new BigDecimal("800000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setCreatedByAdminId(2L);
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));
            when(permissionService.hasPermission(2L, PermissionKey.PRICING)).thenReturn(true);

            assertThatThrownBy(() -> service.approveVoucher(1L))
                    .isInstanceOf(PermissionDeniedException.class);
            verify(voucherRepository, never()).save(any());
        }

        @Test
        @DisplayName("approve non-pending voucher → InvalidRequestException")
        void approve_notPending_shouldThrow() {
            login(2L);
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("800000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setCreatedByAdminId(1L);
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.approveVoucher(1L))
                    .isInstanceOf(InvalidRequestException.class);
            verify(permissionService, never()).hasPermission(any(), any());
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("soft-deletes: archives instead of hard-deleting")
        void delete_archivesVoucher() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("10000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findById(1L)).thenReturn(Optional.of(voucher));

            service.delete(1L);

            ArgumentCaptor<Voucher> captor = ArgumentCaptor.forClass(Voucher.class);
            verify(voucherRepository).save(captor.capture());
            verify(voucherRepository, never()).delete(any());
            assertThat(captor.getValue().getStatus()).isEqualTo(VoucherStatus.ARCHIVED);
        }

        @Test
        @DisplayName("missing voucher → ResourceNotFoundException")
        void delete_missing_shouldThrow() {
            when(voucherRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(1L))
                    .isInstanceOf(ResourceNotFoundException.class);
            verify(voucherRepository, never()).save(any());
        }

        @Test
        @DisplayName("archived voucher is rejected by calculate() same as any inactive voucher")
        void archivedVoucher_rejectedByCalculate() {
            Voucher voucher = createVoucher(VoucherStatus.ARCHIVED, DiscountType.FIXED,
                    new BigDecimal("10000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            when(voucherRepository.findByCode("TEST10")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.calculate("TEST10", new BigDecimal("50000"), 1L))
                    .isInstanceOf(InvalidRequestException.class);
        }
    }

    @Nested
    @DisplayName("Campaign.perUserLimit enforcement")
    class CampaignPerUserLimit {

        @Test
        @DisplayName("claimVoucher rejects when user already reached campaign perUserLimit across sibling vouchers")
        void claimVoucher_exceedsCampaignLimit_throws() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("20000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setId(10L);
            voucher.setCampaignId(77L);
            voucher.setMaxPerUser(5);

            Voucher sibling = Voucher.builder().id(11L).campaignId(77L).build();
            Campaign campaign = Campaign.builder().id(77L).perUserLimit(1).build();

            when(voucherRepository.findByCodeForUpdate("CAMP1")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.countByUserIdAndVoucherIdAndClaimedTrue(42L, 10L)).thenReturn(0L);
            when(campaignRepository.findByIdForUpdate(77L)).thenReturn(Optional.of(campaign));
            when(voucherRepository.findByCampaignId(77L)).thenReturn(List.of(voucher, sibling));
            when(userVoucherRepository.countByUserIdAndVoucherIdIn(42L, List.of(10L, 11L))).thenReturn(1L);

            assertThatThrownBy(() -> service.claimVoucher("CAMP1", 42L))
                    .isInstanceOf(InvalidRequestException.class);
            verify(voucherRepository, never()).useVoucher(any(), any());
        }

        @Test
        @DisplayName("tryRedeem returns false when public code hits campaign perUserLimit")
        void tryRedeem_exceedsCampaignLimit_returnsFalse() {
            Voucher voucher = createVoucher(VoucherStatus.ACTIVE, DiscountType.FIXED,
                    new BigDecimal("20000"), null, BigDecimal.ZERO,
                    100, 0, Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS));
            voucher.setId(10L);
            voucher.setCampaignId(77L);
            voucher.setMaxPerUser(5);

            Campaign campaign = Campaign.builder().id(77L).perUserLimit(1).build();

            when(voucherRepository.findByCodeForUpdate("CAMP1")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                    42L, "CAMP1", UserVoucherStatus.AVAILABLE)).thenReturn(Optional.empty());
            when(userVoucherRepository.countByUserIdAndVoucherIdAndClaimedFalseAndStatus(
                    42L, 10L, UserVoucherStatus.USED)).thenReturn(0L);
            when(campaignRepository.findByIdForUpdate(77L)).thenReturn(Optional.of(campaign));
            when(voucherRepository.findByCampaignId(77L)).thenReturn(List.of(voucher));
            when(userVoucherRepository.countByUserIdAndVoucherIdIn(42L, List.of(10L))).thenReturn(1L);

            assertThat(service.tryRedeem("CAMP1", 42L, "RES-99")).isFalse();
            verify(voucherRepository, never()).useVoucher(any(), any());
        }
    }
}
