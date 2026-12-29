import {
  Component,
  DestroyRef,
  computed,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { CommonModule } from '@angular/common';
import { NzLayoutModule } from 'ng-zorro-antd/layout';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzCardComponent } from 'ng-zorro-antd/card';
import { FormsModule } from '@angular/forms';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzDatePickerModule } from 'ng-zorro-antd/date-picker';
import { DecimalPipe } from '@angular/common';
import { NzDropDownModule } from 'ng-zorro-antd/dropdown';
import { NzMenuModule } from 'ng-zorro-antd/menu';
import { NzGridModule } from 'ng-zorro-antd/grid';
import { NzTabsModule } from 'ng-zorro-antd/tabs';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { DashboardItemComponent } from '@features/admin/dashboard/components/dashboard-item/dashboard-item.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { MovieTableComponent } from '@features/admin/dashboard/components/movie-table/movie-table.component';
import { TheaterTableComponent } from '@features/admin/dashboard/components/theater-table/theater-table.component';
import { OperationsComponent } from '@features/admin/dashboard/components/operations/operations.component';
import { AiInsightsComponent } from '@features/admin/ai-insights/ai-insights.component';
import { PaymentChartComponent } from '@features/admin/dashboard/components/payment-chart/payment-chart.component';
import { TheaterChartComponent } from '@features/admin/dashboard/components/theater-chart/theater-chart.component';
import { MovieChartComponent } from '@features/admin/dashboard/components/movie-chart/movie-chart.component';
import { RevenueChartComponent } from '@features/admin/dashboard/components/revenue-chart/revenue-chart.component';
import { TicketComboChartComponent } from '@features/admin/dashboard/components/ticket-combo-chart/ticket-combo-chart.component';
import { ChannelFunnelChartComponent } from '@features/admin/dashboard/components/channel-funnel-chart/channel-funnel-chart.component';
import { PeakHourHeatmapComponent } from '@features/admin/dashboard/components/peak-hour-heatmap/peak-hour-heatmap.component';
import { TopComboChartComponent } from '@features/admin/dashboard/components/top-combo-chart/top-combo-chart.component';
import { GenreChartComponent } from '@features/admin/dashboard/components/genre-chart/genre-chart.component';
import { SeatTypeChartComponent } from '@features/admin/dashboard/components/seat-type-chart/seat-type-chart.component';
import { CashflowTrendChartComponent } from '@features/admin/dashboard/components/cashflow-trend-chart/cashflow-trend-chart.component';
import { TranslateService, TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { SettingsService } from '@core/services/ui/settings.service';
import { NzModalService } from 'ng-zorro-antd/modal';
import { ToastService } from '@core/services/ui/toast.service';
import { ReportService } from '@core/services/io/report.service';
import { PaymentService } from '@domain/payment/data-access/payment.service';
import {
  DashboardMetrics,
  OperationAction,
} from '@domain/dashboard/models/dashboard.model';
import {
  DashboardState,
  DashboardStore,
} from '@features/admin/dashboard/dashboard.store';

@Component({
  selector: 'app-dashboard',
  imports: [
    CommonModule,
    NzLayoutModule,
    NzSelectModule,
    NzSwitchModule,
    NzCardComponent,
    NzGridModule,
    NzButtonModule,
    NzDatePickerModule,
    RevenueChartComponent,
    MovieChartComponent,
    TheaterChartComponent,
    PaymentChartComponent,
    TicketComboChartComponent,
    ChannelFunnelChartComponent,
    PeakHourHeatmapComponent,
    TopComboChartComponent,
    GenreChartComponent,
    SeatTypeChartComponent,
    CashflowTrendChartComponent,
    TheaterTableComponent,
    MovieTableComponent,
    CurrencyFormatPipe,
    FormsModule,
    DecimalPipe,
    NzDropDownModule,
    NzMenuModule,
    DashboardItemComponent,
    LucideAngularModule,
    TranslatePipe,
    NzAlertModule,
    NzTabsModule,
  NzSpinModule,
    OperationsComponent,
    AiInsightsComponent,
  ],
  templateUrl: './dashboard.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService],
})
export class DashboardComponent implements OnInit {
  private readonly TAB_KEYS = ['overview', 'analytics', 'operations', 'ai'] as const;
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly selectedTabIndex = signal(0);
  readonly dashboardStore = inject(DashboardStore);
  private reportService = inject(ReportService);
  private paymentService = inject(PaymentService);
  private modalService = inject(NzModalService);
  private toast = inject(ToastService);
  private destroyRef = inject(DestroyRef);
  private translate = inject(TranslateService);
  private settings = inject(SettingsService);

  isExporting = false;

  // computed over settings.lang() so quarter labels re-translate live.
  readonly quarters = computed(() => {
    void this.settings.lang();
    return [1, 2, 3, 4].map((q) => ({
      label: this.translate.instant(`admin.dashboard.q${q}`),
      value: q,
    }));
  });

  years = Array.from({ length: 5 }, (_, i) => new Date().getFullYear() - i);

  ngOnInit(): void {
    const tab = this.route.snapshot.queryParamMap.get('tab');
    const idx = this.TAB_KEYS.indexOf((tab ?? 'overview') as (typeof this.TAB_KEYS)[number]);
    if (idx >= 0) this.selectedTabIndex.set(idx);
  }

  onTabIndexChange(index: number): void {
    this.selectedTabIndex.set(index);
    const key = this.TAB_KEYS[index] ?? 'overview';
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: key === 'overview' ? null : key },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  readonly granularity = computed(() =>
    this.dashboardStore.filterType() === 'quarter' ||
    this.dashboardStore.filterType() === 'year'
      ? 'week'
      : 'day',
  );

  trendPercent(key: keyof DashboardMetrics): number | null {
    const current = this.dashboardStore.metrics()?.[key];
    const previous = this.dashboardStore.previousMetrics()?.[key];
    if (
      current === undefined ||
      previous === undefined ||
      previous === null ||
      previous === 0 ||
      current === null
    ) {
      return null;
    }
    return ((current - previous) / previous) * 100;
  }

  onFilterChange(key: keyof DashboardState, value: DashboardState[keyof DashboardState]) {
    this.dashboardStore.updateFilter(key, value);
  }

  refreshData() {
    this.dashboardStore.loadSummary();
  }

  resetFilters() {
    this.dashboardStore.resetFilters();
  }

  resolveOperation(action: OperationAction) {
    const reload = () => this.dashboardStore.loadOperations();
    if (action.action === 'retry') {
      this.paymentService
        .reCheck(action.method ?? 'UNKNOWN', action.id)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (status) => {
            const paid = status === 'PAID';
            this.toast.createNotification({
              type: paid ? 'success' : 'warning',
              title: this.translate.instant('admin.dashboard.operations.retry'),
              message: this.translate.instant(
                paid
                  ? 'admin.dashboard.operations.retryPaid'
                  : 'admin.dashboard.operations.retryStillFailed',
              ),
            });
            reload();
          },
        });
      return;
    }
    const isApprove = action.action === 'approve';
    this.modalService.confirm({
      nzTitle: this.translate.instant(
        isApprove ? 'refund.approve' : 'refund.reject',
      ),
      nzContent: this.translate.instant(
        isApprove ? 'refund.approveConfirm' : 'refund.rejectConfirm',
      ),
      nzOkText: this.translate.instant('common.confirm'),
      nzOkDanger: !isApprove,
      nzCancelText: this.translate.instant('common.cancel'),
      nzOnOk: () => {
        const call = isApprove
          ? this.paymentService.approveRefund(action.id)
          : this.paymentService.rejectRefund(action.id);
        call.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: () => {
            this.toast.createNotification({
              type: 'success',
              title: this.translate.instant(
                isApprove ? 'refund.approve' : 'refund.reject',
              ),
              message: this.translate.instant(
                isApprove ? 'refund.approved' : 'refund.rejected',
              ),
            });
            reload();
          },
        });
      },
    });
  }

  async exportReport(type: 'pdf' | 'excel') {
    if (this.isExporting) return;
    this.isExporting = true;
    try {
      const { saveAs } = await import('file-saver');
      const { startDate, endDate } = this.dashboardStore.getFilterPayload();
      this.reportService
        .downloadReport(type, startDate, endDate)
        .pipe(
          takeUntilDestroyed(this.destroyRef),
          finalize(() => {
            this.isExporting = false;
          }),
        )
        .subscribe({
          next: (res) => {
            const ext = type === 'excel' ? 'xlsx' : type;
            saveAs(res, `report.${ext}`);
          },
          error: () => {
            this.dashboardStore.setError(
              this.translate.instant('admin.dashboard.exportFailed'),
            );
          },
        });
    } catch {
      this.isExporting = false;
      this.dashboardStore.setError(
        this.translate.instant('admin.dashboard.exportFailed'),
      );
    }
  }
}
