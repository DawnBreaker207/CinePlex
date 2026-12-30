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
  templateUrl: './customer-lookup.component.html',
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
