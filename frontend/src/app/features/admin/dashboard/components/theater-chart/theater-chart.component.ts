import {
  Component,
  computed,
  inject,
  input,
  ChangeDetectionStrategy,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import type { EChartsCoreOption } from 'echarts/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import { LucideAngularModule } from 'lucide-angular';
import { TopTheater } from '@domain/dashboard/models/dashboard.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CHART_COLORS } from '@shared/utils/colors';

@Component({
  selector: 'app-theater-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, TranslatePipe],
  templateUrl: './theater-chart.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TheaterChartComponent {
  private readonly translate = inject(TranslateService);
  private readonly langChange = toSignal(this.translate.onLangChange);
  theaters = input<TopTheater[]>([]);
  options = computed<EChartsCoreOption>(() => {
    this.langChange();
    const theaters = this.theaters().filter((t) => t.totalRevenue > 0);
    const name = theaters.map((t) => t.theaterName);
    const data = theaters.map((t) => t.totalRevenue);
    const formatVnd = (val: number) =>
      new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(val);
    const formatAxisVnd = (val: number) => {
      if (val >= 1_000_000) return `${(val / 1_000_000).toFixed(val % 1_000_000 === 0 ? 0 : 1)} tr`;
      if (val >= 1_000) return `${Math.round(val / 1_000)}k`;
      return `${val}`;
    };
    return {
      tooltip: {
        trigger: 'item',
        valueFormatter: (value: unknown) =>
          typeof value === 'number' ? formatVnd(value) : '',
      },
      grid: {
        left: '3%',
        right: '4%',
        bottom: '3%',
        containLabel: true,
        top: '10%',
      },
      xAxis: {
        type: 'category',
        data: name,
        axisLabel: {
          interval: 0,
          rotate: theaters.length > 4 ? 30 : 0,
          color: CHART_COLORS.textSecondary(),
        },
        axisTick: {
          show: false,
        },
        axisLine: {
          lineStyle: {
            color: CHART_COLORS.border(),
          },
        },
      },
      yAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.textSecondary(),
          formatter: formatAxisVnd,
        },
        splitLine: {
          lineStyle: {
            type: 'dashed',
            color: CHART_COLORS.border(),
          },
        },
      },
      series: [
        {
          name: this.translate.instant('admin.dashboard.chart.revenue'),
          type: 'bar',
          barWidth: '40%',
          data: data,
          itemStyle: {
            color: {
              type: 'linear',
              x: 0,
              y: 0,
              x2: 0,
              y2: 1,
              colorStops: [
                { offset: 0, color: CHART_COLORS.primary() },
                { offset: 1, color: CHART_COLORS.primary() + '66' },
              ],
            },
            borderRadius: [4, 4, 0, 0],
          },
        },
      ],
    };
  });
}
