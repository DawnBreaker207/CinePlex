import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzDrawerModule } from 'ng-zorro-antd/drawer';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { UserService } from '@domain/user/data-access/user.service';
import { User } from '@domain/user/models/user.model';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { ReservationProfile } from '@domain/reservation/models/reservation.model';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { TicketPrintSlipComponent } from '@shared/components/ticket-print-slip/ticket-print-slip.component';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-customer-lookup',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    TranslatePipe,
    NzButtonModule,
    NzDrawerModule,
    NzIconModule,
    NzInputModule,
    NzTableModule,
    NzTagModule,
    CurrencyFormatPipe,
    TicketPrintSlipComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-dvh bg-[var(--color-bg-admin)] py-6 px-4 sm:px-6 lg:px-8">
      <div class="mb-6">
        <h1 class="text-2xl font-bold text-[var(--color-surface)] m-0">
          {{ 'admin.customers.title' | translate }}
        </h1>
        <p class="text-sm text-[var(--color-text-secondary)] mt-1 mb-0">
          {{ 'admin.customers.subtitle' | translate }}
        </p>
      </div>

      <div class="mb-6 rounded-2xl border border-[var(--color-border)] bg-surface-card p-4">
        <div class="flex flex-col sm:flex-row gap-3">
          <input
            nz-input
            class="rounded-xl flex-1 max-w-md"
            [placeholder]="'admin.customers.searchPlaceholder' | translate"
            [attr.aria-label]="'admin.customers.searchPlaceholder' | translate"
            [ngModel]="query()"
            (ngModelChange)="query.set($event)"
            (keyup.enter)="load()"
          />
          <button nz-button nzType="primary" class="rounded-full px-5 font-semibold" (click)="load()">
            <nz-icon nzType="search" aria-hidden="true" />
            {{ 'common.search' | translate }}
          </button>
        </div>
      </div>

      @if (error(); as err) {
        <div class="mb-4 rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
          {{ err }}
        </div>
      }

      <div class="rounded-2xl border border-[var(--color-border)] bg-surface-card p-5 overflow-x-auto">
        <nz-table
          [nzData]="users()"
          [nzLoading]="loading()"
          [nzFrontPagination]="true"
          [nzPageSize]="10"
          [nzNoResult]="'common.noData' | translate"
        >
          <thead>
            <tr>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'admin.customers.username' | translate }}</th>
              <th class="font-semibold text-[var(--color-muted)]">Email</th>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'common.status' | translate }}</th>
              <th class="font-semibold text-right text-[var(--color-muted)]">{{ 'common.action' | translate }}</th>
            </tr>
          </thead>
          <tbody>
            @for (u of users(); track u.userId) {
              <tr>
                <td class="font-medium text-[var(--color-surface)]">{{ u.username }}</td>
                <td class="text-sm text-[var(--color-text-secondary)]">{{ u.email }}</td>
                <td>
                  <nz-tag [nzColor]="u.isActive ? 'success' : 'default'" class="m-0 rounded-full">
                    {{ (u.isActive ? 'admin.customers.active' : 'admin.customers.inactive') | translate }}
                  </nz-tag>
                </td>
                <td class="text-right">
                  <button nz-button nzType="default" nzSize="small" class="rounded-full" (click)="openHistory(u)">
                    <nz-icon nzType="history" aria-hidden="true" />
                    {{ 'admin.customers.viewHistory' | translate }}
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </nz-table>
      </div>

      <nz-drawer
        [nzVisible]="selectedUser() !== null"
        [nzWidth]="560"
        [nzTitle]="drawerTitle()"
        (nzOnClose)="closeHistory()"
      >
        <ng-container *nzDrawerContent>
          @if (historyLoading()) {
            <p class="text-sm text-[var(--color-muted)]">{{ 'common.loading' | translate }}</p>
          } @else if (bookings().length === 0) {
            <p class="text-sm text-[var(--color-muted)]">{{ 'common.noData' | translate }}</p>
          } @else {
            <div class="space-y-3">
              @for (b of bookings(); track b.reservationCode || b.reservationId) {
                <div class="rounded-2xl border border-[var(--color-border)] bg-[var(--color-surface-elevated)] p-4 space-y-2">
                  <div class="flex items-start justify-between gap-2">
                    <div class="min-w-0">
                      <p class="m-0 text-sm font-bold text-[var(--color-surface)] truncate">{{ b.movieTitle }}</p>
                      <p class="m-0 text-xs text-[var(--color-muted)] tabular-nums">
                        {{ b.theater }} · {{ b.date | date: 'dd/MM/yyyy' }} {{ b.time }}
                      </p>
                    </div>
                    <span class="font-mono text-xs font-semibold text-primary shrink-0">
                      {{ b.reservationCode || b.reservationId }}
                    </span>
                  </div>
                  <div class="flex items-center justify-between pt-2 border-t border-[var(--color-border)]">
                    <span class="text-sm font-bold tabular-nums text-[var(--color-surface)]">
                      {{ b.amount | currencyFormat }}
                    </span>
                    <app-ticket-print-slip
                      mode="button"
                      [data]="{
                        reservationCode: b.reservationCode || b.reservationId || '',
                        theaterName: b.theater,
                        movieTitle: b.movieTitle,
                        roomName: b.room,
                        showTime: b.time,
                        showDate: b.date,
                        seats: b.seats,
                        customerName: selectedUser()?.username || '',
                        totalAmount: b.amount
                      }"
                    />
                  </div>
                </div>
              }
            </div>
          }
        </ng-container>
      </nz-drawer>
    </div>
  `,
})
export class CustomerLookupComponent implements OnInit {
  private readonly userService = inject(UserService);
  private readonly reservationService = inject(ReservationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly query = signal('');
  readonly users = signal<User[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly selectedUser = signal<User | null>(null);
  readonly bookings = signal<ReservationProfile[]>([]);
  readonly historyLoading = signal(false);

  drawerTitle(): string {
    const u = this.selectedUser();
    return u ? `${u.username} (${u.email})` : '';
  }

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.error.set(null);
    this.userService
      .getAll({ query: this.query().trim() || undefined, page: 0, size: 50 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => {
          this.users.set(page.content ?? []);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  openHistory(user: User) {
    this.selectedUser.set(user);
    this.bookings.set([]);
    this.historyLoading.set(true);
    this.reservationService
      .getUserReservation(user.userId, 'CONFIRMED')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => {
          this.bookings.set(page.content ?? []);
          this.historyLoading.set(false);
        },
        error: () => {
          this.historyLoading.set(false);
        },
      });
  }

  closeHistory() {
    this.selectedUser.set(null);
    this.bookings.set([]);
  }
}
