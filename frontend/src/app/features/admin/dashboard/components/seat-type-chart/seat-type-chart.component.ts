import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { SeatTypePoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';

const SEAT_LABELS: Record<string, string> = {
  NORMAL: 'Ghế Thường',
  VIP: 'Ghế VIP',
  COUPLE: 'Ghế Đôi (Couple)',
  WHEELCHAIR: 'Ghế Hỗ trợ',
};

@Component({
  selector: 'app-seat-type-chart',
  imports: [NgxEchartsDirective, LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './seat-type-chart.component.html',
})
export class SeatTypeChartComponent {
  data = input<SeatTypePoint[]>([]);

  protected readonly options = computed<EChartsCoreOption>(() => {
    const rows = this.data();
    const palette = [CHART_COLORS.primary(), CHART_COLORS.warning(), CHART_COLORS.info(), CHART_COLORS.success()];
    return {
      tooltip: {
        trigger: 'item',
        formatter: (p: { name: string; value: number; percent: number; data?: { revenue?: number } }) =>
          `${p.name}<br/>Số vé: <b>${p.value}</b> (${p.percent}%)<br/>Doanh thu: <b>${Number(p.data?.revenue ?? 0).toLocaleString('vi-VN')} đ</b>`,
      },
      legend: {
        bottom: 0,
        textStyle: { color: CHART_COLORS.textSecondary(), fontSize: 12 },
      },
      series: [
        {
          name: 'Loại ghế',
          type: 'pie',
          radius: ['46%', '72%'],
          center: ['50%', '43%'],
          itemStyle: { borderColor: 'transparent', borderWidth: 2 },
          label: { show: false },
          data: rows.map((r, i) => ({
            name: SEAT_LABELS[r.seatType] ?? r.seatType,
            value: r.ticketsSold,
            revenue: r.revenue,
            itemStyle: { color: palette[i % palette.length] },
          })),
        },
      ],
    };
  });
}
