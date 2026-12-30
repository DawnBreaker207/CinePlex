import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { TopComboPoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';

@Component({
  selector: 'app-top-combo-chart',
  imports: [NgxEchartsDirective, LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './top-combo-chart.component.html',
})
export class TopComboChartComponent {
  data = input<TopComboPoint[]>([]);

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
          return `${row.comboName}<br/>Doanh thu: <b>${row.revenue.toLocaleString('vi-VN')} đ</b><br/>Số lượng: <b>${row.quantitySold}</b>`;
        },
      },
      grid: { left: 10, right: 20, top: 8, bottom: 8, containLabel: true },
      xAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.muted(),
          fontSize: 11,
          formatter: (v: number) => (v >= 1_000_000 ? `${(v / 1_000_000).toFixed(1)}tr` : `${Math.round(v / 1_000)}k`),
        },
        splitLine: { lineStyle: { color: CHART_COLORS.border() } },
      },
      yAxis: {
        type: 'category',
        data: rows.map((r) => r.comboName),
        axisLabel: { color: CHART_COLORS.textSecondary(), fontSize: 11 },
      },
      series: [
        {
          name: 'Doanh thu Combo',
          type: 'bar',
          barMaxWidth: 22,
          itemStyle: { color: CHART_COLORS.warning(), borderRadius: [0, 4, 4, 0] },
          data: rows.map((r) => r.revenue),
        },
      ],
    };
  });
}
