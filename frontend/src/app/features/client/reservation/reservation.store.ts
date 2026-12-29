import {
  ReservationInitRequest,
  ReservationInitResponse,
} from '@domain/reservation/models/reservation.model';
import {
  patchState,
  signalStore,
  withComputed,
  withHooks,
  withMethods,
  withState,
} from '@ngrx/signals';
import { computed, inject } from '@angular/core';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { pipe, switchMap, tap } from 'rxjs';
import { tapResponse } from '@ngrx/operators';
import { StorageService } from '@core/services/storage/storage.service';
import { Router } from '@angular/router';
import { DOCUMENT } from '@angular/common';
import { PaymentService } from '@domain/payment/data-access/payment.service';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';
import { AuthStore } from '@core/auth/auth.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { TranslateService } from '@ngx-translate/core';
import { errorMessage } from '@shared/utils/error.helper';
import {
  buildHoldPayload,
  formatCountdownTTL,
  initialState,
  ReservationState,
  toPaymentMethod,
} from './reservation-store.helper';

export type { ReservationState };
export { initialState };

const HEARTBEAT_MS = 45_000;

export const ReservationStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withComputed((store) => ({
    remainingTime: computed(() => store.currentTTL()?.ttl),
    formattedTTL: computed(() => formatCountdownTTL(store.currentTTL()?.ttl)),
  })),
  withMethods(
    (
      store,
      reservationService = inject(ReservationService),
      storageService = inject(StorageService),
      router = inject(Router),
      authStore = inject(AuthStore),
      showtimeStore = inject(ShowtimeStore),
      theaterStore = inject(TheaterStore),
      document = inject(DOCUMENT),
      seatStore = inject(SeatStore),
      paymentService = inject(PaymentService),
      translate = inject(TranslateService),
    ) => {
      let timerIdx: ReturnType<typeof setInterval> | null = null;
      let heartbeat: ReturnType<typeof setInterval> | null = null;

      const stopHeartbeat = () => {
        if (heartbeat) {
          clearInterval(heartbeat);
          heartbeat = null;
        }
      };

      const stopCountdown = () => {
        if (timerIdx) {
          clearInterval(timerIdx);
          timerIdx = null;
        }
        stopHeartbeat();
      };

      const holdSeatsImpl = (silent = false) => {
        const theater = theaterStore.selectedTheater();
        const payload = buildHoldPayload(
          store.reservationId(),
          authStore.jwt()?.userId,
          showtimeStore.selectedShowtime()?.id,
          seatStore.selectedSeats().map((s) => s.id),
        );
        if (!payload || !theater) return;

        storageService.setItem('reservationState', {
          ...payload,
          theaterId: theater.id,
        });
        if (!silent) {
          patchState(store, {
            holdingSeats: true,
            loading: true,
            saving: true,
            error: null,
          });
        }
        reservationService.holdReservationSeat(payload).subscribe({
          next: () => {
            if (!silent) patchState(store, { loading: false, saving: false });
          },
          error: (err) => {
            const status = (err as { status?: number })?.status;
            if (silent && status === 409 && store.onCheckoutStep()) return;
            if (status === 401) {
              stopHeartbeat();
              patchState(store, { loading: false, saving: false, holdingSeats: false });
              return;
            }
            if (silent) stopHeartbeat();
            patchState(store, {
              error: errorMessage(err),
              loading: false,
              saving: false,
              holdingSeats: false,
            });
          },
        });
      };

      const startHeartbeat = () => {
        stopHeartbeat();
        heartbeat = setInterval(() => {
          if (!store.reservationId() || seatStore.selectSeatsCount() === 0 || store.submittingPayment()) {
            return;
          }
          holdSeatsImpl(true);
        }, HEARTBEAT_MS);
      };

      const startCountdown = (ttl: number) => {
        stopCountdown();
        patchState(store, () => ({
          currentTTL: {
            reservationId: store.reservationId() || '',
            ttl,
            expiredAt: new Date(Date.now() + ttl * 1000),
          },
        }));

        timerIdx = setInterval(() => {
          const left = store.currentTTL()?.ttl;
          if (!left || left <= 0) {
            stopCountdown();
            if (store.onPaymentStep()) {
              patchState(store, {
                currentTTL: null,
                expiredAtCheckout: true,
                error: translate.instant('reservation.expired'),
              });
              return;
            }
            patchState(store, {
              currentTTL: null,
              reservationId: null,
              error: translate.instant('reservation.expired'),
            });
            router.navigate(['/home']);
            return;
          }
          patchState(store, (s) => ({
            currentTTL: s.currentTTL ? { ...s.currentTTL, ttl: s.currentTTL.ttl - 1 } : null,
          }));
        }, 1000);
      };

      const handlePaymentError = (err: unknown) => {
        const status = (err as { status?: number })?.status;
        if (status === 401) {
          patchState(store, {
            submittingPayment: false,
            paymentError: translate.instant('reservation.sessionExpiredRetry'),
          });
          return;
        }
        storageService.removeItem('lastPayment');
        if (status === 409) {
          storageService.removeItem('reservationState');
          stopCountdown();
          patchState(store, {
            submittingPayment: false,
            reservationId: null,
            currentTTL: null,
            paymentError: translate.instant('reservation.expired'),
          });
          router.navigate(['/home']);
          return;
        }
        patchState(store, {
          submittingPayment: false,
          paymentError: errorMessage(err) || translate.instant('reservation.paymentFailed'),
        });
      };

      const applySession = (res: ReservationInitResponse) => {
        const reservationId = res.reservationCode ?? res.reservationId ?? '';
        patchState(store, {
          reservationId,
          currentTTL: { reservationId, ttl: res.ttl, expiredAt: new Date(res.expiredAt) },
          saving: false,
          loading: false,
        });
        startCountdown(res.ttl);
        startHeartbeat();
        return reservationId;
      };

      return {
        initReservation: rxMethod<ReservationInitRequest>(
          pipe(
            tap(() => patchState(store, { loading: true, saving: true, error: null })),
            switchMap((req) =>
              reservationService.initReservation(req).pipe(
                tapResponse({
                  next: (res) => {
                    const reservationId = applySession(res);
                    storageService.setItem('reservationState', {
                      reservationId,
                      userId: req.userId,
                      showtimeId: req.showtimeId,
                      theaterId: req.theaterId,
                    });
                    router.navigate([`/reservation/${reservationId}/${req.showtimeId}`]);
                  },
                  error: (err) => patchState(store, { error: errorMessage(err), loading: false }),
                }),
              ),
            ),
          ),
        ),
        holdSeats: (silent = false) => holdSeatsImpl(silent),
        pay: (radioValue: string, voucherCode?: string, comboAmount = 0) => {
          const resId = store.reservationId();
          const seatsTotal = seatStore.totalPrice();
          const payableBase = seatsTotal + Math.max(0, comboAmount);
          if (!resId || !seatsTotal || !seatStore.selectSeatsCount()) return;

          patchState(store, { paymentError: null, submittingPayment: true });
          const provider = toPaymentMethod(radioValue);
          storageService.setItem('lastPayment', { provider, reservationId: resId });

          const startPayment = (payableAmount: number) =>
            paymentService
              .createPayment({
                reservationId: resId,
                amount: payableAmount,
                paymentType: provider,
                seatIds: seatStore.selectedSeats().map((s) => s.id),
              })
              .subscribe({
                next: (url) => document.defaultView?.open(url, '_self'),
                error: handlePaymentError,
              });

          if (voucherCode) {
            reservationService.applyVoucher(resId, voucherCode).subscribe({
              next: (discount) => startPayment(discount?.finalAmount ?? payableBase),
              error: handlePaymentError,
            });
          } else {
            startPayment(payableBase);
          }
        },
        confirm: (reservationId: string) => {
          stopCountdown();
          patchState(store, { reservationId, currentTTL: null, loading: false, saving: false, error: null });
        },
        cancel: () => {
          stopCountdown();
          patchState(store, initialState);
        },
        restore: rxMethod<{ reservationId: string }>(
          pipe(
            tap(() => patchState(store, { loading: true, saving: true })),
            switchMap(({ reservationId }) =>
              reservationService.restoreReservation(reservationId).pipe(
                tapResponse({
                  next: (res) => applySession(res),
                  error: (err) => {
                    storageService.removeItem('reservationState');
                    patchState(store, { error: errorMessage(err), saving: false });
                    router.navigate(['/home']);
                  },
                }),
              ),
            ),
          ),
        ),
        startCountdown,
        stopCountdown,
        _cleanup: () => stopCountdown(),
        updateTTL: (ttl: number) => {
          const current = store.currentTTL();
          if (current) patchState(store, { currentTTL: { ...current, ttl } });
        },
        resetHolding: () => patchState(store, { holdingSeats: false }),
        setCheckoutStep: (onCheckoutStep: boolean, onPaymentStep: boolean) =>
          patchState(store, { onCheckoutStep, onPaymentStep }),
        clearError: () => patchState(store, { error: null }),
      };
    },
  ),
  withHooks({
    onDestroy(store) {
      store._cleanup();
    },
  }),
);
