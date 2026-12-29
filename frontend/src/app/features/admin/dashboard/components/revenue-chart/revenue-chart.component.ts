import {
  Component,
  computed,
  inject,
  input,
  ChangeDetectionStrategy,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { RevenuePoint, DailyForecast } from '@domain/dashboard/models/dashboard.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CHART_COLORS } from '@shared/utils/colors';
import dayjs from 'dayjs';

@Component({
  selector: 'app-revenue-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, TranslatePipe],
  templateUrl: './revenue-chart.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RevenueChartComponent {
  private readonly translate = inject(TranslateService);
  private readonly langChange = toSignal(this.translate.onLangChange);
  revenues = input<RevenuePoint[]>([]);
  forecast = input<DailyForecast[]>([]);
  granularity = input<'day' | 'week' | 'month'>('day');

  private readonly grouped = computed(() => {
    const revenues = this.revenues();
    const granularity = this.granularity();
    if (granularity === 'day') {
      return revenues.map((r) => ({
        label: dayjs(r.date).format('DD/MM'),
        value: r.revenue,
      }));
    }
    const key =
      granularity === 'week'
        ? (d: dayjs.Dayjs) => d.startOf('week')
        : (d: dayjs.Dayjs) => d.startOf('month');
    const map = new Map<string, { label: string; sum: number }>();
    for (const r of revenues) {
      const bucket = key(dayjs(r.date));
      const id = bucket.toISOString();
      const entry = map.get(id) ?? {
        label:
          granularity === 'week'
            ? bucket.format('DD/MM')
            : bucket.format('MM/yyyy'),
        sum: 0,
      };
      entry.sum += r.revenue;
      map.set(id, entry);
    }
    return [...map.values()].map((p) => ({ label: p.label, value: p.sum }));
  });

  options = computed<EChartsCoreOption>(() => {
    this.langChange();
    const revenueLabel = this.translate.instant('admin.dashboard.chart.revenue');
    const forecastLabel = this.translate.instant('admin.dashboard.chart.forecast');
    const points = this.grouped();
    const showForecast = this.granularity() === 'day' && this.forecast().length > 0;
    const forecastPoints = showForecast
      ? this.forecast().map((f) => ({
          label: dayjs(f.date).format('DD/MM'),
          value: f.projectedRevenue,
        }))
      : [];
    const date = [
      ...points.map((p) => p.label),
      ...forecastPoints.map((p) => p.label),
    ];
    const revenue = points.map((p) => p.value);
    const primary = CHART_COLORS.primary();
    const gold = CHART_COLORS.warning();
    const formatVnd = (val: number) =>
      new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(val);
    const formatAxisVnd = (val: number) => {
      if (val >= 1_000_000) return `${(val / 1_000_000).toFixed(val % 1_000_000 === 0 ? 0 : 1)} tr`;
      if (val >= 1_000) return `${Math.round(val / 1_000)}k`;
      return `${val}`;
    };
    // Bridge the last actual revenue point into the first forecast segment so the line stays continuous.
    const bridgedForecast =
      forecastPoints.length > 0
        ? revenue.length > 0
          ? [
              ...revenue.slice(0, -1).map(() => null),
              revenue[revenue.length - 1],
              ...forecastPoints.map((p) => p.value),
            ]
          : forecastPoints.map((p) => p.value)
        : [];
    return {
      tooltip: {
        trigger: 'axis',
        valueFormatter: (value: unknown) =>
          typeof value === 'number' ? formatVnd(value) : '',
      },
      legend: {
        show: forecastPoints.length > 0,
        data: [revenueLabel, forecastLabel],
        top: 0,
        textStyle: { color: CHART_COLORS.textSecondary() },
      },
      grid: {
        left: '3%',
        right: '4%',
        bottom: '3%',
        containLabel: true,
        top: '14%',
      },
      xAxis: {
        type: 'category',
        data: date,
        axisLine: {
          lineStyle: {
            color: CHART_COLORS.border(),
          },
        },
        axisLabel: {
          color: CHART_COLORS.textSecondary(),
        },
      },
      yAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.textSecondary(),
          formatter: formatAxisVnd,
        },
        axisLine: {
          show: false,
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
          name: revenueLabel,
          type: 'line',
          data: revenue,
          smooth: true,
          showSymbol: false,
          areaStyle: {
            color: {
              type: 'linear',
              x: 0,
              y: 0,
              x2: 0,
              y2: 1,
              colorStops: [
                {
                  offset: 0,
                  color: primary + '33',
                },
                {
                  offset: 1,
                  color: primary + '00',
                },
              ],
            },
          },
          itemStyle: {
            color: primary,
          },
          lineStyle: {
            width: 3,
          },
        },
        ...(forecastPoints.length > 0
          ? [
              {
                name: forecastLabel,
                type: 'line' as const,
                data: bridgedForecast,
                smooth: true,
                showSymbol: false,
                itemStyle: { color: gold },
                lineStyle: { width: 2, type: 'dashed' as const, color: gold },
              },
            ]
          : []),
      ],
    };
  });
}
