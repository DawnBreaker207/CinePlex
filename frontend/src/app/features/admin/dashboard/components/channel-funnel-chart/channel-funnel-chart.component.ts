import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChannelPoint, PaymentStatusPoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';

const CHANNEL_LABELS: Record<string, string> = {
  ONLINE: 'Đặt vé Online',
  COUNTER: 'Tại quầy (POS)',
};

const STATUS_META: Record<string, { label: string; colorClass: string }> = {
  PAID: { label: 'Thành công', colorClass: 'text-emerald-500' },
  REFUNDED: { label: 'Hoàn tiền', colorClass: 'text-amber-500' },
  FAILED: { label: 'Thất bại', colorClass: 'text-rose-500' },
  PENDING: { label: 'Đang chờ', colorClass: 'text-[var(--color-muted)]' },
};

@Component({
  selector: 'app-channel-funnel-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, DecimalPipe, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './channel-funnel-chart.component.html',
})
export class ChannelFunnelChartComponent {
  private translate = inject(TranslateService);
  channels = input<ChannelPoint[]>([]);
  paymentStatuses = input<PaymentStatusPoint[]>([]);

  protected readonly statusCards = computed(() => {
    const rows = this.paymentStatuses();
    const total = rows.reduce((s, r) => s + r.count, 0) || 1;
    return rows.slice(0, 3).map((r) => {
      const meta = STATUS_META[r.status] ?? { label: r.status, colorClass: 'text-[var(--color-surface)]' };
      return {
        status: r.status,
        label: meta.label,
        count: r.count,
        pct: ((r.count / total) * 100).toFixed(1),
        colorClass: meta.colorClass,
      };
    });
  });

  protected readonly options = computed<EChartsCoreOption>(() => {
    const rows = this.channels();
    return {
      tooltip: {
        trigger: 'item',
        formatter: (p: { name: string; value: number; percent: number; data?: { orders?: number } }) =>
          `${p.name}<br/>Doanh thu: <b>${Number(p.value).toLocaleString('vi-VN')} đ</b> (${p.percent}%)<br/>Số đơn: <b>${p.data?.orders ?? 0}</b>`,
      },
      legend: {
        bottom: 0,
        textStyle: { color: CHART_COLORS.textSecondary(), fontSize: 12 },
      },
      series: [
        {
          name: 'Kênh bán',
          type: 'pie',
          radius: ['48%', '74%'],
          center: ['50%', '44%'],
          itemStyle: { borderColor: 'transparent', borderWidth: 2 },
          label: { show: false },
          data: rows.map((r, i) => ({
            name:
              r.channel === 'ONLINE'
                ? this.translate.instant('admin.dashboard.channelOnline')
                : r.channel === 'COUNTER'
                  ? this.translate.instant('admin.dashboard.channelCounter')
                  : (CHANNEL_LABELS[r.channel] ?? r.channel),
            value: r.revenue,
            orders: r.orders,
            itemStyle: { color: i === 0 ? CHART_COLORS.info() : CHART_COLORS.primary() },
          })),
        },
      ],
    };
  });
}
