import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { PeakHourCell } from '@domain/dashboard/models/dashboard.model';
import { CHART_COLORS } from '@shared/utils/colors';

// MySQL DAYOFWEEK(): 1=Sun, 2=Mon .. 7=Sat -> display Mon..Sun
const DOW_ORDER = [2, 3, 4, 5, 6, 7, 1];
const DOW_LABELS = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'CN'];

@Component({
  selector: 'app-peak-hour-heatmap',
  imports: [NgxEchartsDirective, LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './peak-hour-heatmap.component.html',
})
export class PeakHourHeatmapComponent {
  data = input<PeakHourCell[]>([]);

  protected readonly options = computed<EChartsCoreOption>(() => {
    const cells = this.data();
    const hours = Array.from(new Set(cells.map((c) => c.hourSlot))).sort((a, b) => a - b);
    const hourLabels = hours.map((h) => `${String(h).padStart(2, '0')}:00`);

    const lookup = new Map<string, number>();
    let maxVal = 1;
    for (const c of cells) {
      lookup.set(`${c.dayOfWeek}-${c.hourSlot}`, c.ticketsSold);
      if (c.ticketsSold > maxVal) maxVal = c.ticketsSold;
    }

    const seriesData: [number, number, number][] = [];
    for (let y = 0; y < DOW_ORDER.length; y++) {
      for (let x = 0; x < hours.length; x++) {
        seriesData.push([x, y, lookup.get(`${DOW_ORDER[y]}-${hours[x]}`) ?? 0]);
      }
    }

    return {
      tooltip: {
        position: 'top',
        formatter: (p: { value: [number, number, number] }) =>
          `${DOW_LABELS[p.value[1]]} • ${hourLabels[p.value[0]]}<br/>Số vé bán: <b>${p.value[2]}</b>`,
      },
      grid: { left: 10, right: 16, top: 12, bottom: 38, containLabel: true },
      xAxis: {
        type: 'category',
        data: hourLabels,
        splitArea: { show: true },
        axisLabel: { color: CHART_COLORS.muted(), fontSize: 11 },
      },
      yAxis: {
        type: 'category',
        data: DOW_LABELS,
        splitArea: { show: true },
        axisLabel: { color: CHART_COLORS.muted(), fontSize: 11 },
      },
      visualMap: {
        min: 0,
        max: maxVal,
        calculable: false,
        orient: 'horizontal',
        left: 'center',
        bottom: 0,
        itemWidth: 12,
        itemHeight: 120,
        textStyle: { color: CHART_COLORS.muted(), fontSize: 11 },
        inRange: {
          color: ['#fff1f2', '#fda4af', '#f43f5e', '#be123c'],
        },
      },
      series: [
        {
          name: 'Số vé',
          type: 'heatmap',
          data: seriesData,
          label: { show: true, fontSize: 10 },
          emphasis: {
            itemStyle: { shadowBlur: 8, shadowColor: 'rgba(0,0,0,0.25)' },
          },
        },
      ],
    };
  });
}
