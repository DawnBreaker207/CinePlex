import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';
import {
  BoxOfficeDayDto,
  CashflowSummaryDto,
  CounterOpsService,
} from '@domain/reservation/data-access/counter-ops.service';
import { formatDate } from '@shared/utils/date.helper';

@Component({
  selector: 'app-pos-day-summary-tab',
  imports: [
    FormsModule,
    DatePipe,
    TranslatePipe,
    NzButtonModule,
    LucideAngularModule,
    NzInputModule,
    NzSelectModule,
    NzTableModule,
    NzTagModule,
    CurrencyFormatPipe,
    AsyncViewComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './pos-day-summary-tab.component.html',
})
export class PosDaySummaryTabComponent implements OnInit {
  private readonly ops = inject(CounterOpsService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  selectedDate = formatDate(new Date()) ?? '';
  shiftLabel = 'FULL_DAY';
  countedCash = 0;
  shiftNotes = '';

  readonly loading = signal(false);
  readonly closing = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly summary = signal<BoxOfficeDayDto | null>(null);
  readonly cashflow = signal<CashflowSummaryDto | null>(null);

  readonly variance = computed(() => (Number(this.countedCash) || 0) - (this.cashflow()?.expectedCash ?? 0));

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set(null);
    const date = this.selectedDate || undefined;
    forkJoin({
      day: this.ops.getBoxOfficeDay(date),
      cf: this.ops.getCashflow(date),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ day, cf }) => {
          this.summary.set(day);
          this.cashflow.set(cf);
          this.countedCash = cf.expectedCash;
          this.loading.set(false);
        },
        error: (err) => {
          this.loadError.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  submitCloseShift(): void {
    this.closing.set(true);
    this.ops
      .closeShift({
        shiftDate: this.selectedDate || undefined,
        shiftLabel: this.shiftLabel,
        countedCash: Number(this.countedCash) || 0,
        notes: this.shiftNotes.trim() || undefined,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.closing.set(false);
          this.shiftNotes = '';
          this.toast.createNotification({
            type: 'success',
            title: 'Đã chốt ca',
            message: `Đã lưu biên bản đối soát ca ${this.shiftLabel}.`,
          });
          this.load();
        },
        error: (err) => {
          this.closing.set(false);
          this.toast.createNotification({
            type: 'error',
            title: 'Lỗi chốt ca',
            message: errorMessage(err),
          });
        },
      });
  }
}
