import { catchError, finalize, forkJoin, of } from 'rxjs';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  OnInit,
  signal,
} from '@angular/core';
import { AiInsightsApiService } from '@domain/ai/data-access/ai-insights.service';
import { DecimalPipe, PercentPipe } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { PageHeaderComponent } from '@shared/components/page-header/page-header.component';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NgxEchartsDirective } from 'ngx-echarts';
import type { EChartsCoreOption } from 'echarts/core';
import { LucideAngularModule } from 'lucide-angular';
import { CHART_COLORS } from '@shared/utils/colors';
import dayjs from 'dayjs';

export type AnomalySeverity = 'HIGH' | 'MEDIUM' | 'LOW';
export type AnomalyStatus = 'OPEN' | 'REVIEWED' | 'RESOLVED';
export type InsightSeverity = 'HIGH' | 'MEDIUM' | 'INFO' | 'WARNING' | 'SUCCESS';

interface AnomalyFlag {
  id: number;
  flagType: string;
  severity: AnomalySeverity | string;
  subjectType?: string;
  subjectId?: string;
  targetType?: string;
  targetId?: string;
  score: number;
  evidence?: string;
  reason?: string;
  status?: AnomalyStatus | string;
  resolved?: boolean;
  detectedAt: string;
}

interface DemandSegment {
  segment: string;
  count: number;
  avgBookings90d: number;
  avgSpend: number;
  avgWeekendShare: number;
  avgVoucherShare: number;
}

interface AiInsight {
  type: string;
  severity: InsightSeverity | string;
  title: string;
  detail: string;
}

interface ForecastPoint {
  date: string;
  dayOfWeek: string;
  projectedRevenue: number;
  sampleDays: number;
}

const SEGMENT_LABELS: Record<string, string> = {
  HIGH_VALUE_WEEKEND: 'Khách VIP Cuối tuần',
  DEAL_SEEKER: 'Khách săn Ưu đãi',
  FREQUENT_REGULAR: 'Khách hàng Thân thiết',
  OCCASIONAL: 'Khách vãng lai / Mới',
};

const DOW_VI: Record<string, string> = {
  MONDAY: 'T2',
  TUESDAY: 'T3',
  WEDNESDAY: 'T4',
  THURSDAY: 'T5',
  FRIDAY: 'T6',
  SATURDAY: 'T7',
  SUNDAY: 'CN',
};

@Component({
  selector: 'app-ai-insights',
  imports: [
    DecimalPipe,
    PercentPipe,
    TranslatePipe,
    PageHeaderComponent,
    AsyncViewComponent,
    NzTableModule,
    NzTagModule,
    NgxEchartsDirective,
    LucideAngularModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ai-insights.component.html',
})
export class AiInsightsComponent implements OnInit {
  private readonly aiApi = inject(AiInsightsApiService);
  private readonly translate = inject(TranslateService);
  readonly embedded = input<boolean>(false);
  readonly loading = signal(false);
  readonly flagsError = signal<string | null>(null);
  readonly segmentsError = signal<string | null>(null);
  readonly flags = signal<AnomalyFlag[]>([]);
  readonly segments = signal<DemandSegment[]>([]);
  readonly insights = signal<AiInsight[]>([]);
  readonly forecast = signal<ForecastPoint[]>([]);

  protected readonly forecastOptions = computed<EChartsCoreOption>(() => {
    const rows = this.forecast();
    return {
      tooltip: {
        trigger: 'axis',
        valueFormatter: (v: unknown) => `${Math.round(Number(v ?? 0)).toLocaleString('vi-VN')} đ`,
      },
      grid: { left: 10, right: 16, top: 14, bottom: 8, containLabel: true },
      xAxis: {
        type: 'category',
        data: rows.map((r) => `${DOW_VI[r.dayOfWeek] ?? ''} ${dayjs(r.date).format('DD/MM')}`),
        axisLabel: { color: CHART_COLORS.muted(), fontSize: 11 },
      },
      yAxis: {
        type: 'value',
        axisLabel: {
          color: CHART_COLORS.muted(),
          fontSize: 11,
          formatter: (v: number) => (v >= 1_000_000 ? `${(v / 1_000_000).toFixed(1)}tr` : `${Math.round(v / 1_000)}k`),
        },
        splitLine: { lineStyle: { color: CHART_COLORS.border() } },
      },
      series: [
        {
          name: 'Dự báo doanh thu',
          type: 'bar',
          barMaxWidth: 22,
          itemStyle: { color: CHART_COLORS.warning(), borderRadius: [4, 4, 0, 0] },
          data: rows.map((r) => Math.round(r.projectedRevenue)),
        },
        {
          name: 'Xu hướng',
          type: 'line',
          smooth: true,
          itemStyle: { color: CHART_COLORS.primary() },
          data: rows.map((r) => Math.round(r.projectedRevenue)),
        },
      ],
    };
  });

  protected readonly segmentOptions = computed<EChartsCoreOption>(() => {
    const rows = this.segments();
    const palette = [CHART_COLORS.primary(), CHART_COLORS.info(), CHART_COLORS.warning(), CHART_COLORS.success()];
    return {
      tooltip: {
        trigger: 'item',
        formatter: (p: { name: string; value: number; percent: number }) =>
          `${p.name}<br/>Số khách: <b>${p.value}</b> (${p.percent}%)`,
      },
      legend: {
        bottom: 0,
        textStyle: { color: CHART_COLORS.textSecondary(), fontSize: 11 },
      },
      series: [
        {
          name: 'Phân khúc',
          type: 'pie',
          radius: ['46%', '72%'],
          center: ['50%', '43%'],
          itemStyle: { borderColor: 'transparent', borderWidth: 2 },
          label: { show: false },
          data: rows.map((s, i) => ({
            name: this.segmentLabel(s.segment),
            value: s.count,
            itemStyle: { color: palette[i % palette.length] },
          })),
        },
      ],
    };
  });

  ngOnInit(): void {
    this.reload();
  }

  segmentLabel(code: string): string {
    return SEGMENT_LABELS[code] ?? code;
  }

  insightTagColor(severity: InsightSeverity | string): string {
    const upper = severity.toUpperCase();
    if (upper === 'HIGH' || upper === 'ERROR') return 'error';
    if (upper === 'MEDIUM' || upper === 'WARNING') return 'warning';
    if (upper === 'SUCCESS') return 'success';
    return 'processing';
  }

  flagTagColor(flag: AnomalyFlag): string {
    const st = (flag.status ?? (flag.resolved ? 'RESOLVED' : 'OPEN')).toUpperCase();
    if (st === 'RESOLVED') return 'success';
    if (st === 'REVIEWED') return 'processing';
    return 'warning';
  }

  flagStatusLabel(flag: AnomalyFlag): string {
    const st = (flag.status ?? (flag.resolved ? 'RESOLVED' : 'OPEN')).toUpperCase();
    if (st === 'RESOLVED') return 'Đã xử lý';
    if (st === 'REVIEWED') return 'Đã xem xét';
    return 'Đang mở';
  }

  reload(): void {
    this.loading.set(true);
    this.flagsError.set(null);
    this.segmentsError.set(null);

    forkJoin({
      flags: this.aiApi.getFlags<AnomalyFlag[] | { content?: AnomalyFlag[] }>().pipe(
        catchError(() => {
          this.flagsError.set(this.translate.instant('admin.ai.flagsError'));
          return of(null);
        }),
      ),
      segments: this.aiApi.getSegments<DemandSegment[]>().pipe(
        catchError(() => {
          this.segmentsError.set(this.translate.instant('admin.ai.segmentsError'));
          return of(null);
        }),
      ),
      insights: this.aiApi.getInsights<AiInsight[]>().pipe(catchError(() => of(null))),
      forecast: this.aiApi.getForecast<ForecastPoint[]>(14).pipe(catchError(() => of(null))),
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ flags, segments, insights, forecast }) => {
        const flagData = flags?.data;
        this.flags.set(Array.isArray(flagData) ? flagData : (flagData?.content ?? []));
        this.segments.set(Array.isArray(segments?.data) ? segments.data : []);
        this.insights.set(Array.isArray(insights?.data) ? insights.data : []);
        this.forecast.set(Array.isArray(forecast?.data) ? forecast.data : []);
      });
  }
}
