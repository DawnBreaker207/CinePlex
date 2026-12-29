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
  template: `
    <div class="admin-page space-y-5">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3 pb-3 border-b border-[var(--color-border)]">
        <div>
          <h1 class="text-lg font-semibold text-[var(--color-surface)] tracking-tight m-0">
            {{ 'sidebar.promotions' | translate }}
          </h1>
          <p class="text-xs text-[var(--color-muted)] m-0 mt-0.5">
            {{ 'admin.campaign.subtitle' | translate }}
          </p>
        </div>
      </div>

      <div role="tablist" class="admin-segmented">
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'vouchers'"
          [attr.data-active]="activeTab() === 'vouchers'"
          (click)="setTab('vouchers')"
        >
          <i-lucide name="tag" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'profile.voucher' | translate }}</span>
        </button>
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'campaigns'"
          [attr.data-active]="activeTab() === 'campaigns'"
          (click)="setTab('campaigns')"
        >
          <i-lucide name="flame" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'sidebar.campaigns' | translate }}</span>
        </button>
      </div>

      @if (activeTab() === 'campaigns') {
        <app-admin-campaigns [embedded]="true" />
      } @else {
        <app-voucher-list [embedded]="true" />
      }
    </div>
  `,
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
