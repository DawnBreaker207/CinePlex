import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { errorMessage } from '@shared/utils/error.helper';
import {
  BoxOfficeDayDto,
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
    NzIconDirective,
    NzInputModule,
    NzTableModule,
    NzTagModule,
    CurrencyFormatPipe,
    AsyncViewComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="space-y-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <input
            type="date"
            nz-input
            class="rounded-xl w-44"
            [(ngModel)]="selectedDate"
            (ngModelChange)="load()"
          />
          <button
            nz-button
            nzType="default"
            class="h-8 px-3 rounded-full text-xs inline-flex items-center gap-1"
            [nzLoading]="loading()"
            (click)="load()"
          >
            <nz-icon nzType="reload" aria-hidden="true" />
            {{ 'common.reload' | translate }}
          </button>
        </div>
      </div>

      <app-async-view
        [loading]="loading()"
        [error]="loadError()"
        [empty]="!loading() && !loadError() && !summary()"
        [emptyText]="'pos.day.empty' | translate"
        (retry)="load()"
      >
      @if (summary(); as s) {
        <div class="admin-kpi-strip">
          <div class="admin-kpi-chip">
            <span class="text-xs text-[var(--color-muted)]">{{ 'pos.day.counterTickets' | translate }}</span>
            <span class="text-lg font-bold tabular-nums text-[var(--color-surface)]">{{ s.counterTicketOrders }}</span>
          </div>
          <div class="admin-kpi-chip">
            <span class="text-xs text-[var(--color-muted)]">{{ 'pos.day.onlineCollected' | translate }}</span>
            <span class="text-lg font-bold tabular-nums text-success">{{ s.onlineOrdersCollected }}</span>
          </div>
          <div class="admin-kpi-chip">
            <span class="text-xs text-[var(--color-muted)]">{{ 'pos.day.counterCombos' | translate }}</span>
            <span class="text-lg font-bold tabular-nums text-amber-700 dark:text-warning">{{ s.counterComboOrders }}</span>
          </div>
          <div class="admin-kpi-chip">
            <span class="text-xs text-[var(--color-muted)]">{{ 'pos.day.totalRevenue' | translate }}</span>
            <span class="text-lg font-bold tabular-nums text-primary">{{ s.totalCounterRevenue | currencyFormat }}</span>
          </div>
        </div>

        <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] overflow-hidden px-4 pb-4 pt-3">
          <nz-table
            class="admin-dense-table"
            [nzData]="s.recentEntries"
            [nzLoading]="loading()"
            [nzFrontPagination]="true"
            [nzPageSize]="10"
            [nzNoResult]="'pos.day.empty' | translate"
          >
            <thead>
              <tr>
                <th>{{ 'common.type' | translate }}</th>
                <th>{{ 'pos.pickup.orderCode' | translate }}</th>
                <th>{{ 'pos.customerName' | translate }}</th>
                <th>{{ 'common.status' | translate }}</th>
                <th class="text-right">{{ 'common.total' | translate }}</th>
                <th>{{ 'common.time' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (entry of s.recentEntries; track entry.code) {
                <tr>
                  <td>
                    <nz-tag [nzColor]="entry.type === 'TICKET' ? 'blue' : 'gold'" class="m-0 rounded-full text-xs">
                      {{ entry.type }}
                    </nz-tag>
                  </td>
                  <td class="font-mono text-xs font-semibold text-primary">{{ entry.code }}</td>
                  <td class="text-sm text-[var(--color-surface)]">{{ entry.customerName || '—' }}</td>
                  <td>
                    <nz-tag nzColor="success" class="m-0 rounded-full text-xs">{{ entry.status }}</nz-tag>
                  </td>
                  <td class="text-right font-semibold tabular-nums whitespace-nowrap">
                    {{ entry.amount | currencyFormat }}
                  </td>
                  <td class="text-xs tabular-nums text-[var(--color-muted)] whitespace-nowrap">
                    {{ entry.timestamp | date: 'HH:mm dd/MM' }}
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      }
      </app-async-view>
    </div>
  `,
})
export class PosDaySummaryTabComponent implements OnInit {
  private readonly ops = inject(CounterOpsService);
  private readonly destroyRef = inject(DestroyRef);

  selectedDate = formatDate(new Date()) ?? '';
  readonly loading = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly summary = signal<BoxOfficeDayDto | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set(null);
    this.ops
      .getBoxOfficeDay(this.selectedDate || undefined)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.summary.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loadError.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }
}
