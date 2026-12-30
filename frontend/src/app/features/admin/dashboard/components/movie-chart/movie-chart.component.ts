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
import { TopMovie } from '@domain/dashboard/models/dashboard.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CHART_COLORS } from '@shared/utils/colors';

@Component({
  selector: 'app-movie-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, TranslatePipe],
  templateUrl: './movie-chart.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MovieChartComponent {
  private readonly translate = inject(TranslateService);
  private readonly langChange = toSignal(this.translate.onLangChange);
  movies = input<TopMovie[]>([]);
  options = computed<EChartsCoreOption>(() => {
    this.langChange();
    const movies = this.movies().filter((m) => m.revenue > 0);
    const name = movies.map((m) => m.movieName);
    const data = movies.map((m) => m.revenue);
    const formatVnd = (val: number) =>
      new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(val);
    const formatAxisVnd = (val: number) => {
      if (val >= 1_000_000) return `${(val / 1_000_000).toFixed(val % 1_000_000 === 0 ? 0 : 1)} tr`;
      if (val >= 1_000) return `${Math.round(val / 1_000)}k`;
      return `${val}`;
    };
    return {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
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
        type: 'value',
        boundaryGap: [0, 0.01],
        axisLabel: {
          color: CHART_COLORS.textSecondary(),
          formatter: formatAxisVnd,
        },
        splitLine: {
          lineStyle: { type: 'dashed', color: CHART_COLORS.border() },
        },
      },
      yAxis: {
        type: 'category',
        data: name,
        axisLabel: { color: CHART_COLORS.textSecondary() },
        axisLine: { show: false },
        axisTick: { show: false },
      },
      ...(name.length > 10
        ? {
            dataZoom: [
              { type: 'inside', yAxisIndex: 0, startValue: 0, endValue: 9 },
              { type: 'slider', yAxisIndex: 0, startValue: 0, endValue: 9 },
            ],
          }
        : {}),
      series: [
        {
          name: this.translate.instant('admin.dashboard.chart.revenue'),
          type: 'bar',
          data: data,
          itemStyle: {
            color: CHART_COLORS.primary(),
            borderRadius: [0, 4, 4, 0],
          },
          barWidth: 20,
        },
      ],
    };
  });
}
