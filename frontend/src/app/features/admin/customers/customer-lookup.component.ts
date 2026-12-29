import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { LucideAngularModule } from 'lucide-angular';
import { UserService } from '@domain/user/data-access/user.service';
import { User } from '@domain/user/models/user.model';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { ReservationProfile } from '@domain/reservation/models/reservation.model';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { TicketPrintSlipComponent } from '@shared/components/ticket-print-slip/ticket-print-slip.component';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES } from '@core/constants/enum';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-customer-lookup',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    TranslatePipe,
    NzButtonModule,
    NzInputModule,
    NzTableModule,
    NzTagModule,
    LucideAngularModule,
    CurrencyFormatPipe,
    TicketPrintSlipComponent,
    AdminDrawerShellComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="admin-page space-y-5">
      <div>
        <div class="flex items-baseline gap-2.5 flex-wrap">
          <h1 class="m-0">{{ 'admin.customers.title' | translate }}</h1>
          <span class="text-sm font-medium text-[var(--color-muted)] tabular-nums">{{ users().length }}</span>
        </div>
        <p class="text-sm text-[var(--color-muted)] mt-1 mb-0">
          {{ 'admin.customers.subtitle' | translate }}
        </p>
      </div>

      @if (error(); as err) {
        <div class="rounded-[6px] border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
          {{ err }}
        </div>
      }

      <div class="admin-surface overflow-hidden">
        <div class="px-4 py-3.5 border-b border-[var(--color-border)] flex flex-col sm:flex-row gap-2.5">
          <ng-template #custSearchIcon>
            <i-lucide name="search" [size]="15" [strokeWidth]="1.75" class="text-[var(--color-muted)]" aria-hidden="true" />
          </ng-template>
          <nz-input-group [nzPrefix]="custSearchIcon" class="flex-1 max-w-md">
            <input
              nz-input
              [placeholder]="'admin.customers.searchPlaceholder' | translate"
              [attr.aria-label]="'admin.customers.searchPlaceholder' | translate"
              [ngModel]="query()"
              (ngModelChange)="query.set($event)"
              (keyup.enter)="load()"
            />
          </nz-input-group>
          <button nz-button nzType="default" class="inline-flex items-center gap-1.5" (click)="load()">
            <i-lucide name="search" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
            <span>{{ 'common.search' | translate }}</span>
          </button>
        </div>

        <div class="overflow-x-auto">
          <nz-table
            class="admin-dense-table"
            [nzData]="users()"
            [nzLoading]="loading()"
            [nzFrontPagination]="true"
            [nzPageSize]="10"
            [nzNoResult]="'common.noData' | translate"
          >
            <thead>
              <tr>
                <th>{{ 'admin.customers.username' | translate }}</th>
                <th>Email</th>
                <th>{{ 'common.status' | translate }}</th>
                <th class="text-right">{{ 'common.action' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (u of users(); track u.userId) {
                <tr>
                  <td class="font-medium text-[var(--color-surface)]">{{ u.username }}</td>
                  <td class="text-[var(--color-text-secondary)] font-mono text-xs">{{ displayEmail(u.email) }}</td>
                  <td>
                    <nz-tag [nzColor]="u.isActive ? 'success' : 'default'" class="m-0">
                      {{ (u.isActive ? 'admin.customers.active' : 'admin.customers.inactive') | translate }}
                    </nz-tag>
                  </td>
                  <td class="text-right">
                    <button nz-button nzType="default" nzSize="small" class="inline-flex items-center gap-1.5" (click)="openHistory(u)">
                      <i-lucide name="history" [size]="13" [strokeWidth]="1.75" aria-hidden="true" />
                      <span>{{ 'admin.customers.viewHistory' | translate }}</span>
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      </div>

      <app-admin-drawer-shell
        [visible]="selectedUser() !== null"
        [title]="selectedUser()?.username || ''"
        [subtitle]="selectedUser() ? displayEmail(selectedUser()!.email) : ''"
        [width]="560"
        [readOnly]="true"
        [showFooter]="false"
        [maskClosable]="true"
        (closed)="closeHistory()"
      >
        @if (historyLoading()) {
          <p class="text-sm text-[var(--color-muted)]">{{ 'common.loading' | translate }}</p>
        } @else if (bookings().length === 0) {
          <p class="text-sm text-[var(--color-muted)]">{{ 'common.noData' | translate }}</p>
        } @else {
          <div class="space-y-3">
            @for (b of bookings(); track b.reservationCode || b.reservationId) {
              <div class="rounded-[8px] border border-[var(--color-border)] bg-[var(--color-surface-elevated)] p-4 space-y-2">
                <div class="flex items-start justify-between gap-2">
                  <div class="min-w-0">
                    <p class="m-0 text-sm font-semibold text-[var(--color-surface)] truncate">{{ b.movieTitle }}</p>
                    <p class="m-0 text-xs text-[var(--color-muted)] tabular-nums mt-0.5">
                      {{ b.theater }} · {{ b.date | date: 'dd/MM/yyyy' }} {{ b.time }}
                    </p>
                  </div>
                  <span class="font-mono text-xs font-medium text-[var(--color-text-secondary)] shrink-0">
                    {{ b.reservationCode || b.reservationId }}
                  </span>
                </div>
                <div class="flex items-center justify-between pt-2 border-t border-[var(--color-border)]">
                  <span class="text-sm font-semibold tabular-nums text-[var(--color-surface)]">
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
      </app-admin-drawer-shell>
    </div>
  `,
})
export class CustomerLookupComponent implements OnInit {
  private readonly userService = inject(UserService);
  private readonly reservationService = inject(ReservationService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly canViewFullPii = computed(() => this.authService.hasAnyRole([...MANAGER_ROLES]));

  displayEmail(email: string | null | undefined): string {
    if (!email) return '—';
    if (this.canViewFullPii()) return email;
    const [local, domain] = email.split('@');
    if (!domain) return '***';
    const visible = local.slice(0, Math.min(2, local.length));
    return `${visible}***@${domain}`;
  }

  readonly query = signal('');
  readonly users = signal<User[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly selectedUser = signal<User | null>(null);
  readonly bookings = signal<ReservationProfile[]>([]);
  readonly historyLoading = signal(false);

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
