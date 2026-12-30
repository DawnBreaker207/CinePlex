import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { GenreRevenuePoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';

@Component({
  selector: 'app-genre-chart',
  imports: [NgxEchartsDirective, LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './genre-chart.component.html',
})
export class GenreChartComponent {
  data = input<GenreRevenuePoint[]>([]);

  protected readonly options = computed<EChartsCoreOption>(() => {
    const rows = [...this.data()].reverse();
    return {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (params: unknown) => {
          const item = Array.isArray(params) ? params[0] : params;
          const idx = (item as { dataIndex: number }).dataIndex;
          const row = rows[idx];
          if (!row) return '';
          return `${row.genreName}<br/>Doanh thu: <b>${row.revenue.toLocaleString('vi-VN')} đ</b><br/>Vé bán: <b>${row.ticketsSold}</b>`;
        },
      },
      grid: { left: 10, right: 20, top: 8, bottom: 8, containLabel: true },
      xAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.muted(),
          fontSize: 11,
          formatter: (v: number) => (v >= 1_000_000 ? `${(v / 1_000_000).toFixed(0)}tr` : `${Math.round(v / 1_000)}k`),
        },
        splitLine: { lineStyle: { color: CHART_COLORS.border() } },
      },
      yAxis: {
        type: 'category',
        data: rows.map((r) => r.genreName),
        axisLabel: { color: CHART_COLORS.textSecondary(), fontSize: 11 },
      },
      series: [
        {
          name: 'Doanh thu',
          type: 'bar',
          barMaxWidth: 20,
          itemStyle: { color: CHART_COLORS.info(), borderRadius: [0, 4, 4, 0] },
          data: rows.map((r) => r.revenue),
        },
      ],
    };
  });
}
