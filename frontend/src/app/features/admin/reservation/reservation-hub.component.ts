import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { AuthService } from '@core/auth/auth.service';
import { PRIVILEGED_ROLES } from '@core/constants/enum';
import { ReservationComponent } from './reservation.component';
import { RefundComponent } from '../refund/refund.component';

type ReservationTab = 'orders' | 'refunds';

@Component({
  selector: 'app-reservation-hub',
  imports: [TranslatePipe, LucideAngularModule, ReservationComponent, RefundComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="admin-page space-y-5">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3 pb-3 border-b border-[var(--color-border)]">
        <div>
          <h1 class="text-lg font-semibold text-[var(--color-surface)] tracking-tight m-0">
            {{ 'sidebar.bookings' | translate }}
          </h1>
          <p class="text-xs text-[var(--color-muted)] m-0 mt-0.5">
            {{ 'admin.reservation.subtitle' | translate }}
          </p>
        </div>
      </div>

      @if (canViewRefunds()) {
        <div role="tablist" class="admin-segmented">
          <button
            type="button"
            role="tab"
            class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
            [attr.aria-selected]="activeTab() === 'orders'"
            [attr.data-active]="activeTab() === 'orders'"
            (click)="setTab('orders')"
          >
            <i-lucide name="clipboard-list" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
            <span>{{ 'sidebar.bookings' | translate }}</span>
          </button>
          <button
            type="button"
            role="tab"
            class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
            [attr.aria-selected]="activeTab() === 'refunds'"
            [attr.data-active]="activeTab() === 'refunds'"
            (click)="setTab('refunds')"
          >
            <i-lucide name="rotate-ccw" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
            <span>{{ 'sidebar.refunds' | translate }}</span>
          </button>
        </div>
      }

      @if (activeTab() === 'refunds' && canViewRefunds()) {
        <app-refund [embedded]="true" />
      } @else {
        <app-reservation [embedded]="true" />
      }
    </div>
  `,
})
export class ReservationHubComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly canViewRefunds = computed(() => this.auth.hasAnyRole([...PRIVILEGED_ROLES]));
  readonly activeTab = signal<ReservationTab>('orders');

  ngOnInit(): void {
    const tab = this.route.snapshot.queryParamMap.get('tab');
    if (tab === 'refunds' && this.canViewRefunds()) {
      this.activeTab.set('refunds');
    }
  }

  setTab(tab: ReservationTab): void {
    if (tab === 'refunds' && !this.canViewRefunds()) return;
    this.activeTab.set(tab);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: tab === 'orders' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
