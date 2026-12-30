import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { CashflowTrendPoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';
import dayjs from 'dayjs';

@Component({
  selector: 'app-cashflow-trend-chart',
  imports: [NgxEchartsDirective, LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './cashflow-trend-chart.component.html',
})
export class CashflowTrendChartComponent {
  data = input<CashflowTrendPoint[]>([]);

  protected readonly options = computed<EChartsCoreOption>(() => {
    const rows = this.data();
    return {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        valueFormatter: (v: unknown) => `${Number(v ?? 0).toLocaleString('vi-VN')} đ`,
      },
      legend: {
        top: 0,
        textStyle: { color: CHART_COLORS.textSecondary(), fontSize: 12 },
      },
      grid: { left: 12, right: 16, top: 36, bottom: 8, containLabel: true },
      xAxis: {
        type: 'category',
        data: rows.map((r) => dayjs(r.shiftDate).format('DD/MM')),
        axisLabel: { color: CHART_COLORS.muted(), fontSize: 11 },
      },
      yAxis: [
        {
          type: 'value',
          axisLabel: {
            color: CHART_COLORS.muted(),
            fontSize: 11,
            formatter: (v: number) => (v >= 1_000_000 ? `${(v / 1_000_000).toFixed(1)}tr` : `${Math.round(v / 1_000)}k`),
          },
          splitLine: { lineStyle: { color: CHART_COLORS.border() } },
        },
        {
          type: 'value',
          axisLabel: {
            color: CHART_COLORS.muted(),
            fontSize: 11,
            formatter: (v: number) => `${Math.round(v / 1_000)}k`,
          },
          splitLine: { show: false },
        },
      ],
      series: [
        {
          name: 'Tiền mặt',
          type: 'bar',
          stack: 'cashflow',
          barMaxWidth: 26,
          itemStyle: { color: CHART_COLORS.success() },
          data: rows.map((r) => r.cashAmount),
        },
        {
          name: 'Thẻ POS',
          type: 'bar',
          stack: 'cashflow',
          barMaxWidth: 26,
          itemStyle: { color: CHART_COLORS.info() },
          data: rows.map((r) => r.cardAmount),
        },
        {
          name: 'Chuyển khoản',
          type: 'bar',
          stack: 'cashflow',
          barMaxWidth: 26,
          itemStyle: { color: CHART_COLORS.warning() },
          data: rows.map((r) => r.transferAmount),
        },
        {
          name: 'Hoàn tiền',
          type: 'bar',
          barMaxWidth: 16,
          itemStyle: { color: CHART_COLORS.danger() },
          data: rows.map((r) => r.refundAmount),
        },
        {
          name: 'Chênh lệch ca',
          type: 'line',
          yAxisIndex: 1,
          smooth: true,
          itemStyle: { color: CHART_COLORS.primary() },
          data: rows.map((r) => r.cashVariance),
        },
      ],
    };
  });
}
