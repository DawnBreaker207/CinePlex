import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TicketComboPoint } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';
import dayjs from 'dayjs';

function formatCompactVnd(val: number): string {
  if (val >= 1_000_000) return `${(val / 1_000_000).toFixed(1).replace(/\.0$/, '')} tr`;
  if (val >= 1_000) return `${Math.round(val / 1_000)}k`;
  return `${val}`;
}

@Component({
  selector: 'app-ticket-combo-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ticket-combo-chart.component.html',
})
export class TicketComboChartComponent {
  private translate = inject(TranslateService);
  data = input<TicketComboPoint[]>([]);
  granularity = input<'day' | 'week' | 'month'>('day');

  protected readonly grouped = computed(() => {
    const rows = this.data();
    const gran = this.granularity();
    if (gran === 'day') {
      return rows.map((r) => ({
        label: dayjs(r.date).format('DD/MM'),
        ticket: r.ticketRevenue,
        combo: r.comboRevenue,
      }));
    }
    const keyFn =
      gran === 'week'
        ? (d: dayjs.Dayjs) => d.startOf('week')
        : (d: dayjs.Dayjs) => d.startOf('month');
    const map = new Map<string, { label: string; ticket: number; combo: number }>();
    for (const r of rows) {
      const bucket = keyFn(dayjs(r.date));
      const id = bucket.toISOString();
      const entry = map.get(id) ?? {
        label: gran === 'week' ? bucket.format('DD/MM') : bucket.format('MM/YYYY'),
        ticket: 0,
        combo: 0,
      };
      entry.ticket += r.ticketRevenue;
      entry.combo += r.comboRevenue;
      map.set(id, entry);
    }
    return Array.from(map.values());
  });

  protected readonly options = computed<EChartsCoreOption>(() => {
    const rows = this.grouped();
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
        data: rows.map((r) => r.label),
        axisLabel: { color: CHART_COLORS.muted(), fontSize: 11 },
        axisLine: { lineStyle: { color: CHART_COLORS.border() } },
      },
      yAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.muted(),
          fontSize: 11,
          formatter: (v: number) => formatCompactVnd(v),
        },
        splitLine: { lineStyle: { color: CHART_COLORS.border() } },
      },
      series: [
        {
          name: this.translate.instant('admin.dashboard.ticketRevenue'),
          type: 'bar',
          stack: 'total',
          barMaxWidth: 28,
          itemStyle: { color: CHART_COLORS.primary(), borderRadius: [0, 0, 2, 2] },
          data: rows.map((r) => r.ticket),
        },
        {
          name: 'Combo F&B',
          type: 'bar',
          stack: 'total',
          barMaxWidth: 28,
          itemStyle: { color: CHART_COLORS.warning(), borderRadius: [4, 4, 0, 0] },
          data: rows.map((r) => r.combo),
        },
      ],
    };
  });
}
