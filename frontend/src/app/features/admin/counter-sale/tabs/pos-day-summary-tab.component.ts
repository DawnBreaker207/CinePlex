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
  template: `
    <div class="space-y-5">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <input
            type="date"
            nz-input
            class="w-44"
            [(ngModel)]="selectedDate"
            (ngModelChange)="load()"
          />
          <button
            nz-button
            nzType="default"
            class="inline-flex items-center gap-1.5"
            [nzLoading]="loading()"
            (click)="load()"
          >
            <i-lucide name="refresh-cw" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
            <span>{{ 'common.reload' | translate }}</span>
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
        @if (cashflow(); as cf) {
          <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
            <div class="admin-surface p-4">
              <div class="text-xs text-[var(--color-muted)]">Tiền mặt kỳ vọng</div>
              <div class="text-lg font-semibold tabular-nums text-[var(--color-surface)] mt-1">{{ cf.expectedCash | currencyFormat }}</div>
              <div class="text-xs text-[var(--color-muted)] mt-0.5 tabular-nums">Vé {{ cf.cashTicketAmount | currencyFormat }} · Combo {{ cf.cashComboAmount | currencyFormat }}</div>
            </div>
            <div class="admin-surface p-4">
              <div class="text-xs text-[var(--color-muted)]">Thẻ POS</div>
              <div class="text-lg font-semibold tabular-nums text-[var(--color-surface)] mt-1">{{ cf.cardAmount | currencyFormat }}</div>
            </div>
            <div class="admin-surface p-4">
              <div class="text-xs text-[var(--color-muted)]">Chuyển khoản / Online</div>
              <div class="text-lg font-semibold tabular-nums text-[var(--color-surface)] mt-1">{{ cf.transferAmount | currencyFormat }}</div>
            </div>
            <div class="admin-surface p-4">
              <div class="text-xs text-[var(--color-muted)]">Hoàn tiền</div>
              <div class="text-lg font-semibold tabular-nums text-danger mt-1">{{ cf.refundAmount | currencyFormat }}</div>
            </div>
            <div class="admin-surface p-4">
              <div class="text-xs text-[var(--color-muted)]">Thực thu ròng</div>
              <div class="text-lg font-semibold tabular-nums text-emerald-600 dark:text-emerald-400 mt-1">{{ cf.netTotal | currencyFormat }}</div>
            </div>
          </div>

          <div class="admin-surface p-5 space-y-4">
            <div>
              <h3 class="text-[15px] font-semibold text-[var(--color-surface)] m-0">Đóng ca & đối soát tiền mặt</h3>
              <p class="text-xs text-[var(--color-muted)] m-0 mt-1">Nhập số tiền mặt thực đếm trong két để tính chênh lệch và lưu sổ quỹ.</p>
            </div>
            <div class="grid grid-cols-1 md:grid-cols-4 gap-3 items-end">
              <div>
                <label class="block text-xs font-medium text-[var(--color-muted)] mb-1" for="shift-label">Ca làm</label>
                <nz-select id="shift-label" class="w-full" [(ngModel)]="shiftLabel">
                  <nz-option nzValue="MORNING" nzLabel="Ca sáng" />
                  <nz-option nzValue="AFTERNOON" nzLabel="Ca chiều / tối" />
                  <nz-option nzValue="FULL_DAY" nzLabel="Cả ngày" />
                </nz-select>
              </div>
              <div>
                <label class="block text-xs font-medium text-[var(--color-muted)] mb-1" for="counted-cash">Tiền mặt thực đếm (đ)</label>
                <input id="counted-cash" type="number" nz-input class="tabular-nums" [(ngModel)]="countedCash" min="0" step="1000" />
              </div>
              <div>
                <label class="block text-xs font-medium text-[var(--color-muted)] mb-1" for="shift-notes">Ghi chú chênh lệch</label>
                <input id="shift-notes" nz-input [(ngModel)]="shiftNotes" placeholder="Tùy chọn..." />
              </div>
              <div class="flex items-center justify-between gap-3">
                <div class="text-xs tabular-nums">
                  <span class="block text-[var(--color-muted)]">Chênh lệch</span>
                  <strong [class]="variance() === 0 ? 'text-emerald-600' : variance() > 0 ? 'text-amber-600' : 'text-danger'">
                    {{ variance() > 0 ? '+' : '' }}{{ variance() | currencyFormat }}
                  </strong>
                </div>
                <button nz-button nzType="primary" [nzLoading]="closing()" (click)="submitCloseShift()">
                  Chốt ca
                </button>
              </div>
            </div>
          </div>
        }

        @if (summary(); as s) {
          <div class="admin-surface overflow-hidden">
            <div class="px-5 py-3.5 border-b border-[var(--color-border)] flex flex-wrap items-center justify-between gap-2">
              <h3 class="text-[15px] font-semibold text-[var(--color-surface)] m-0">Giao dịch tại quầy trong ngày</h3>
              <div class="flex flex-wrap gap-3 text-xs text-[var(--color-muted)] tabular-nums">
                <span><strong class="text-[var(--color-surface)]">{{ s.counterTicketOrders }}</strong> {{ 'pos.day.counterTickets' | translate }}</span>
                <span><strong class="text-[var(--color-surface)]">{{ s.onlineOrdersCollected }}</strong> {{ 'pos.day.onlineCollected' | translate }}</span>
                <span><strong class="text-[var(--color-surface)]">{{ s.counterComboOrders }}</strong> {{ 'pos.day.counterCombos' | translate }}</span>
              </div>
            </div>
            <div class="overflow-x-auto">
              <nz-table class="admin-dense-table" [nzData]="s.recentEntries" [nzFrontPagination]="true" [nzPageSize]="10" [nzNoResult]="'pos.day.empty' | translate">
                <thead>
                  <tr>
                    <th>{{ 'common.type' | translate }}</th>
                    <th>{{ 'pos.pickup.orderCode' | translate }}</th>
                    <th>{{ 'pos.customerName' | translate }}</th>
                    <th>{{ 'common.status' | translate }}</th>
                    <th class="text-right">{{ 'common.total' | translate }}</th>
                    <th class="text-right">{{ 'common.time' | translate }}</th>
                  </tr>
                </thead>
                <tbody>
                  @for (entry of s.recentEntries; track entry.code) {
                    <tr>
                      <td class="font-mono text-xs text-[var(--color-text-secondary)]">{{ entry.type }}</td>
                      <td class="font-mono text-sm font-medium text-[var(--color-surface)]">{{ entry.code }}</td>
                      <td class="text-sm text-[var(--color-surface)]">{{ entry.customerName || '—' }}</td>
                      <td><nz-tag nzColor="success" class="m-0">{{ entry.status }}</nz-tag></td>
                      <td class="text-right font-medium tabular-nums whitespace-nowrap">{{ entry.amount | currencyFormat }}</td>
                      <td class="text-right text-xs tabular-nums text-[var(--color-muted)] whitespace-nowrap">{{ entry.timestamp | date: 'HH:mm dd/MM' }}</td>
                    </tr>
                  }
                </tbody>
              </nz-table>
            </div>
          </div>
        }

        @if (cashflow()?.recentCloses?.length) {
          <div class="admin-surface overflow-hidden">
            <div class="px-5 py-3.5 border-b border-[var(--color-border)]">
              <h3 class="text-[15px] font-semibold text-[var(--color-surface)] m-0">Lịch sử chốt ca</h3>
            </div>
            <div class="overflow-x-auto">
              <nz-table class="admin-dense-table" [nzData]="cashflow()!.recentCloses" [nzFrontPagination]="false" [nzShowPagination]="false">
                <thead>
                  <tr>
                    <th>Ngày / Ca</th>
                    <th class="text-right">Kỳ vọng</th>
                    <th class="text-right">Thực đếm</th>
                    <th class="text-right">Chênh lệch</th>
                    <th>Ghi chú</th>
                    <th class="text-right">Thời gian</th>
                  </tr>
                </thead>
                <tbody>
                  @for (c of cashflow()!.recentCloses; track c.id) {
                    <tr>
                      <td class="font-mono text-xs text-[var(--color-surface)]">{{ c.shiftDate }} · {{ c.shiftLabel }}</td>
                      <td class="text-right tabular-nums">{{ c.expectedCash | currencyFormat }}</td>
                      <td class="text-right tabular-nums font-medium">{{ c.countedCash | currencyFormat }}</td>
                      <td class="text-right tabular-nums font-medium" [class]="c.cashVariance === 0 ? 'text-emerald-600' : 'text-danger'">
                        {{ c.cashVariance > 0 ? '+' : '' }}{{ c.cashVariance | currencyFormat }}
                      </td>
                      <td class="text-xs text-[var(--color-text-secondary)]">{{ c.notes || '—' }}</td>
                      <td class="text-right text-xs tabular-nums text-[var(--color-muted)]">{{ c.closedAt | date: 'HH:mm dd/MM' }}</td>
                    </tr>
                  }
                </tbody>
              </nz-table>
            </div>
          </div>
        }
      </app-async-view>
    </div>
  `,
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
