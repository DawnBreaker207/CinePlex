import {
  DashboardExtended,
  DashboardMetrics,
  DashboardQuery,
  DailyForecast,
  PaymentDistribution,
  RevenuePoint,
  TopMovie,
  TopTheater,
} from '@domain/dashboard/models/dashboard.model';
import {
  patchState,
  signalStore,
  withComputed,
  withHooks,
  withMethods,
  withState,
} from '@ngrx/signals';
import { computed, inject } from '@angular/core';
import { Operation } from '@domain/dashboard/models/dashboard.model';
import { DashboardService } from '@domain/dashboard/data-access/dashboard.service';
import { PaymentService } from '@domain/payment/data-access/payment.service';
import { SocketService } from '@core/services/realtime/socket.service';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { catchError, finalize, forkJoin, of, pipe, switchMap, tap } from 'rxjs';
import { formatDate } from '@shared/utils/date.helper';
import { TranslateService } from '@ngx-translate/core';

export interface DashboardState {
  isLoading: boolean;
  error: string | null;
  filterType: 'week' | 'month' | 'quarter' | 'year';
  selectedDate: Date;
  selectedQuarterYear: number;
  selectedQuarter: number;
  metrics: DashboardMetrics | null;
  previousMetrics: DashboardMetrics | null;
  revenues: RevenuePoint[];
  forecast: DailyForecast[];
  payments: PaymentDistribution[];
  theaters: TopTheater[];
  movies: TopMovie[];
  extended: DashboardExtended | null;
  operations: Operation[];
  isAutoUpdate: boolean;
}

export type FilterType = DashboardState['filterType'];

export function computeFilterRange(
  type: FilterType,
  date: Date,
  quarter: number,
  quarterYear: number,
): { start: Date; end: Date } {
  let start: Date;
  let end: Date;

  const month = date.getMonth();
  const year = date.getFullYear();
  const diff = date.getDay() === 0 ? -6 : 1 - date.getDay();
  const startMonth = (quarter - 1) * 3;

  switch (type) {
    case 'week':
      start = new Date(date);
      start.setDate(start.getDate() + diff);

      end = new Date(start);
      end.setDate(start.getDate() + 6);
      break;
    case 'month':
      start = new Date(year, month, 1);
      end = new Date(year, month + 1, 0);
      break;
    case 'quarter':
      start = new Date(quarterYear, startMonth, 1);
      end = new Date(quarterYear, startMonth + 3, 0);
      break;
    case 'year':
      start = new Date(year, 0, 1);
      end = new Date(year, 11, 31);
      break;
    default:
      start = new Date();
      end = new Date();
  }
  return { start, end };
}

export function computePreviousRange(
  type: FilterType,
  date: Date,
  quarter: number,
  quarterYear: number,
): { start: Date; end: Date } {
  switch (type) {
    case 'week': {
      const prevDate = new Date(date);
      prevDate.setDate(prevDate.getDate() - 7);
      return computeFilterRange('week', prevDate, quarter, quarterYear);
    }
    case 'month': {
      const prevDate = new Date(date.getFullYear(), date.getMonth() - 1, 1);
      return computeFilterRange('month', prevDate, quarter, quarterYear);
    }
    case 'quarter': {
      const prevQuarter = quarter === 1 ? 4 : quarter - 1;
      const prevYear = quarter === 1 ? quarterYear - 1 : quarterYear;
      return computeFilterRange('quarter', date, prevQuarter, prevYear);
    }
    case 'year': {
      const prevDate = new Date(date.getFullYear() - 1, 0, 1);
      return computeFilterRange('year', prevDate, quarter, quarterYear);
    }
    default: {
      const prevDate = new Date(date);
      prevDate.setDate(prevDate.getDate() - 1);
      return { start: prevDate, end: prevDate };
    }
  }
}

export const initialState: DashboardState = {
  isLoading: false,
  error: null,
  filterType: 'week',
  selectedDate: new Date(),
  selectedQuarter: Math.floor((new Date().getMonth() + 3) / 3),
  selectedQuarterYear: new Date().getFullYear(),
  metrics: null,
  previousMetrics: null,
  revenues: [],
  forecast: [],
  movies: [],
  theaters: [],
  payments: [],
  extended: null,
  operations: [],
  isAutoUpdate: false,
};
export const DashboardStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withComputed((store) => ({
    getFilterPayload: computed((): DashboardQuery => {
      const date = store.selectedDate();
      const quarter = store.selectedQuarter() || 1;
      const quarterYear = store.selectedQuarterYear() || date.getFullYear();
      const { start, end } = computeFilterRange(
        store.filterType(),
        date,
        quarter,
        quarterYear,
      );
      return {
        startDate: formatDate(start),
        endDate: formatDate(end),
      };
    }),
    getPreviousFilterPayload: computed((): DashboardQuery => {
      const date = store.selectedDate();
      const quarter = store.selectedQuarter() || 1;
      const quarterYear = store.selectedQuarterYear() || date.getFullYear();
      const { start, end } = computePreviousRange(
        store.filterType(),
        date,
        quarter,
        quarterYear,
      );
      return {
        startDate: formatDate(start),
        endDate: formatDate(end),
      };
    }),
  })),
  withMethods(
    (
      store,
      dashboardService = inject(DashboardService),
      paymentService = inject(PaymentService),
      socketService = inject(SocketService),
      translate = inject(TranslateService),
    ) => {
      const applySummary = (
        summary: {
          metrics: DashboardMetrics;
          revenues: RevenuePoint[];
          movies: TopMovie[];
          theaters: TopTheater[];
          payments: PaymentDistribution[];
        },
        previousMetrics: DashboardMetrics | null,
        extended: DashboardExtended | null,
      ) =>
        patchState(store, () => ({
          previousMetrics,
          metrics: summary.metrics,
          revenues: summary.revenues ?? [],
          movies: summary.movies ?? [],
          theaters: summary.theaters ?? [],
          payments: summary.payments ?? [],
          extended,
        }));

      const loadSummary = rxMethod<void>(
        pipe(
          tap(() => patchState(store, { isLoading: true, error: null })),
          switchMap(() =>
            forkJoin({
              current: dashboardService.getSummary(store.getFilterPayload()),
              previous: dashboardService
                .getSummary(store.getPreviousFilterPayload())
                .pipe(catchError(() => of(null))),
              extended: dashboardService
                .getExtended(store.getFilterPayload())
                .pipe(catchError(() => of(null))),
            }).pipe(
              tap(({ current, previous, extended }) => {
                applySummary(current, previous?.metrics ?? null, extended);
              }),
              catchError(() => {
                patchState(store, { error: translate.instant('admin.dashboard.loadFailed') });
                return of(null);
              }),
              finalize(() => patchState(store, { isLoading: false })),
            ),
          ),
        ),
      );

      const loadForecast = rxMethod<void>(
        pipe(
          switchMap(() =>
            dashboardService.getForecast(7).pipe(
              tap((forecast) => patchState(store, { forecast })),
              catchError(() => of(null)),
            ),
          ),
        ),
      );

      return {
        setError: (message: string) => patchState(store, { error: message }),
        clearError: () => patchState(store, { error: null }),
        updateFilter: <K extends keyof DashboardState>(key: K, value: DashboardState[K]) => {
          patchState(store, { [key]: value });
          loadSummary();
        },
        resetFilters: () => {
          patchState(store, {
            filterType: initialState.filterType,
            selectedDate: new Date(),
            selectedQuarter: Math.floor((new Date().getMonth() + 3) / 3),
            selectedQuarterYear: new Date().getFullYear(),
          });
          loadSummary();
        },
        loadOperations: rxMethod<void>(
          pipe(
            switchMap(() =>
              forkJoin({
                refunds: paymentService.getRefundPending().pipe(catchError(() => of([]))),
                failed: paymentService.getFailedPayments().pipe(catchError(() => of([]))),
              }).pipe(
                tap(({ refunds, failed }) =>
                  patchState(store, {
                    operations: [
                      ...failed.map((p) => ({
                        id: p.reservationId,
                        type: 'FAILED_PAYMENT' as const,
                        title: p.reservationId,
                        detail: [p.method, p.statusReason].filter(Boolean).join(' • '),
                        amount: p.amount,
                        method: p.method,
                        time: new Date(p.createdAt).toLocaleString('vi-VN'),
                      })),
                      ...refunds.map((p) => ({
                        id: p.reservationId,
                        type: 'REFUND_REQUEST' as const,
                        title: p.reservationId,
                        detail: p.method,
                        amount: p.amount,
                        method: p.method,
                        time: new Date(p.createdAt).toLocaleString('vi-VN'),
                      })),
                    ],
                  }),
                ),
              ),
            ),
          ),
        ),
        toggleAutoUpdate: () => {
          const state = !store.isAutoUpdate();
          patchState(store, { isAutoUpdate: state });
          if (state) {
            loadSummary();
          }
        },
        loadForecast,
        listenRealtime: rxMethod<void>(
          pipe(
            switchMap(() =>
              socketService.watchEvent<{ action: string }>('/topic/dashboard/update'),
            ),
            tap((data: { action: string }) => {
              if (store.isAutoUpdate() && data.action === 'REFRESH') {
                loadSummary();
              }
            }),
          ),
        ),
        loadSummary,
      };
    },
  ),
  withHooks({
    onInit(store) {
      store.loadSummary();
      store.loadForecast();
      store.loadOperations();
      store.listenRealtime();
    },
  }),
);
