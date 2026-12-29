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
import { PaymentDistribution } from '@domain/dashboard/models/dashboard.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CHART_COLORS } from '@shared/utils/colors';

@Component({
  selector: 'app-payment-chart',
  imports: [NgxEchartsDirective, LucideAngularModule, TranslatePipe],
  templateUrl: './payment-chart.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PaymentChartComponent {
  private readonly translate = inject(TranslateService);
  private readonly langChange = toSignal(this.translate.onLangChange);
  payments = input<PaymentDistribution[]>([]);
  options = computed<EChartsCoreOption>(() => {
    this.langChange();
    const payments = this.payments();
    const chartData = payments.map((p) => ({
      name: p.method,
      value: p.amount,
    }));
    const total = payments.reduce((sum, p) => sum + p.amount, 0);
    const percentByMethod = new Map<string, string>(
      payments.map((p) => [
        p.method,
        total > 0 ? `${Math.round((p.amount / total) * 100)}%` : '0%',
      ]),
    );
    const formatVnd = (val: number) =>
      new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(val);
    return {
      tooltip: {
        trigger: 'item',
        formatter: (params: unknown) => {
          const p = params as { name?: string; value?: number; percent?: number };
          return `${p.name ?? ''}: ${formatVnd(p.value ?? 0)} (${p.percent ?? 0}%)`;
        },
      },
      legend: {
        bottom: 4,
        left: 'center',
        icon: 'circle',
        itemGap: 12,
        textStyle: { color: CHART_COLORS.textSecondary() },
        formatter: (name: string) =>
          total > 0 ? `${name} (${percentByMethod.get(name) ?? '0%'})` : name,
      },
      series: [
        {
          name: this.translate.instant('admin.dashboard.chart.paymentType'),
          type: 'pie',
          radius: ['38%', '64%'],
          center: ['50%', '41%'],
          color: [
            CHART_COLORS.primary(),
            CHART_COLORS.success(),
            CHART_COLORS.warning(),
            CHART_COLORS.info(),
          ],
          itemStyle: {
            borderRadius: 2,
            borderColor: CHART_COLORS.border(),
            borderWidth: 2,
          },
          label: { show: false },
          data: chartData,
        },
      ],
      emphasis: {
        label: { show: true, fontSize: 12, fontWeight: 'bold' },
        itemStyle: {
          shadowBlur: 10,
          shadowOffsetX: 0,
          shadowColor: 'rgba(0, 0, 0, 0.5)',
        },
      },
    };
  });
}
