import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { VoucherListComponent } from '../voucher/voucher-list.component';
import { AdminCampaignsComponent } from '../campaigns/campaigns.component';

type PromotionsTab = 'vouchers' | 'campaigns';

@Component({
  selector: 'app-promotions-hub',
  imports: [TranslatePipe, LucideAngularModule, VoucherListComponent, AdminCampaignsComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './promotions-hub.component.html',
})
export class PromotionsHubComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly activeTab = signal<PromotionsTab>('vouchers');

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.get('tab') === 'campaigns') {
      this.activeTab.set('campaigns');
    }
  }

  setTab(tab: PromotionsTab): void {
    this.activeTab.set(tab);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: tab === 'vouchers' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
