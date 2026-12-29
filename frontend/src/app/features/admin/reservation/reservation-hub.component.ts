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
  templateUrl: './reservation-hub.component.html',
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
