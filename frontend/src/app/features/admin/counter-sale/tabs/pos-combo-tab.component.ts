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
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { ToastService } from '@core/services/ui/toast.service';
import {
  ComboItemDto,
  ReservationService,
} from '@domain/reservation/data-access/reservation.service';
import { CounterOpsService } from '@domain/reservation/data-access/counter-ops.service';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-pos-combo-tab',
  imports: [
    FormsModule,
    TranslatePipe,
    NzButtonModule,
    LucideAngularModule,
    NzInputModule,
    NzSpinModule,
    CurrencyFormatPipe,
    AsyncViewComponent,
    PreventDoubleClickDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
      <div class="lg:col-span-8 bg-surface-card rounded-[6px] border border-[var(--color-border)] p-4 space-y-3">
        <div class="flex items-center justify-between">
          <h3 class="text-sm font-bold text-[var(--color-surface)] m-0">
            {{ 'pos.combo.pickTitle' | translate }}
          </h3>
          @if (loading()) {
            <nz-spin nzSimple nzSize="small" />
          }
        </div>

        <app-async-view
          [loading]="loading()"
          [error]="loadError()"
          [empty]="!loading() && !loadError() && combos().length === 0"
          [emptyText]="'admin.combo.empty' | translate"
          (retry)="loadCombos()"
        >
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
          @for (combo of combos(); track combo.id) {
            @let qty = qtyOf(combo.id);
            <div
              class="rounded-[4px] border p-3 flex flex-col justify-between gap-2 transition-colors"
              [class]="qty > 0
                ? 'border-primary bg-primary/5'
                : 'border-[var(--color-border)] bg-[var(--color-surface-elevated)]'"
            >
              <div>
                <div class="flex items-center justify-between gap-2">
                  <span class="font-semibold text-sm text-[var(--color-surface)]">{{ combo.name }}</span>
                  <span class="font-mono text-xs text-[var(--color-muted)]">{{ combo.code }}</span>
                </div>
                @if (combo.description) {
                  <p class="text-xs text-[var(--color-muted)] mt-1 mb-0">{{ combo.description }}</p>
                }
              </div>

              <div class="flex items-center justify-between pt-2 border-t border-[var(--color-border)]">
                <span class="font-bold tabular-nums text-sm text-[var(--color-surface)]">
                  {{ combo.price | currencyFormat }}
                </span>
                <div class="inline-flex items-center gap-2">
                  <button
                    type="button"
                    class="w-8 h-8 rounded-[4px] border border-[var(--color-border)] bg-surface-card text-[var(--color-surface)] flex items-center justify-center cursor-pointer disabled:opacity-40"
                    [disabled]="qty === 0"
                    [attr.aria-label]="'common.decrease' | translate"
                    (click)="changeQty(combo.id, -1)"
                  >
                    <i-lucide name="minus" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
                  </button>
                  <span class="w-6 text-center font-semibold tabular-nums text-sm text-[var(--color-surface)]">{{ qty }}</span>
                  <button
                    type="button"
                    class="w-8 h-8 rounded-[4px] border border-[var(--color-border)] bg-surface-card hover:border-primary hover:text-primary text-[var(--color-surface)] flex items-center justify-center cursor-pointer disabled:opacity-40 transition-colors"
                    [disabled]="qty >= 20"
                    [attr.aria-label]="'common.increase' | translate"
                    (click)="changeQty(combo.id, 1)"
                  >
                    <i-lucide name="plus" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
                  </button>
                </div>
              </div>
            </div>
          }
        </div>
        </app-async-view>
      </div>

      <div class="lg:col-span-4 bg-surface-card rounded-[6px] border border-[var(--color-border)] p-4 space-y-4">
        <h3 class="text-sm font-bold text-[var(--color-surface)] m-0">
          {{ 'pos.combo.checkoutTitle' | translate }}
        </h3>

        <div class="space-y-2 text-xs">
          @if (selectedItems().length === 0) {
            <p class="text-[var(--color-muted)] m-0">{{ 'pos.combo.noneSelected' | translate }}</p>
          } @else {
            @for (item of selectedItems(); track item.comboId) {
              <div class="flex justify-between gap-2 text-[var(--color-surface)]">
                <span>{{ item.name }} × {{ item.quantity }}</span>
                <span class="tabular-nums font-semibold">{{ item.subtotal | currencyFormat }}</span>
              </div>
            }
          }
        </div>

        <div class="pt-3 border-t border-[var(--color-border)] flex justify-between items-center">
          <span class="text-xs font-semibold text-[var(--color-muted)]">{{ 'common.total' | translate }}</span>
          <span class="text-xl font-bold tabular-nums text-[var(--color-surface)]">{{ total() | currencyFormat }}</span>
        </div>

        <div class="space-y-2.5">
          <div>
            <label for="pos-combo-customer" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
              {{ 'pos.customerName' | translate }}
            </label>
            <input id="pos-combo-customer" nz-input class="w-full" [(ngModel)]="customerName" />
          </div>
          <div>
            <label for="pos-combo-rescode" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
              {{ 'pos.combo.linkReservation' | translate }}
            </label>
            <input id="pos-combo-rescode" nz-input class="w-full font-mono uppercase" placeholder="CP-..." [(ngModel)]="reservationCode" />
          </div>
          <div>
            <span class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
              {{ 'pos.paymentMethod' | translate }}
            </span>
            <div class="flex flex-wrap gap-1.5" role="radiogroup" [attr.aria-label]="'pos.paymentMethod' | translate">
              @for (m of ['CASH', 'CARD', 'VIETQR']; track m) {
                <button
                  type="button"
                  role="radio"
                  [attr.aria-checked]="payMethod === m"
                  (click)="payMethod = m"
                  class="h-9 px-3.5 rounded-[4px] text-xs font-semibold border cursor-pointer transition-colors"
                  [class]="payMethod === m
                    ? 'bg-[var(--color-surface)] text-[var(--color-bg)] border-[var(--color-surface)]'
                    : 'bg-surface-card text-[var(--color-text-secondary)] border-[var(--color-border)] hover:border-[var(--color-surface)]'"
                >
                  {{ m }}
                </button>
              }
            </div>
          </div>
        </div>

        <button
          nz-button
          nzType="primary"
          class="w-full h-10 rounded-[4px] font-semibold"
          dawnPreventDoubleClick
          [nzLoading]="submitting()"
          [disabled]="selectedItems().length === 0 || submitting()"
          (click)="submit()"
        >
          {{ 'pos.combo.sellBtn' | translate }}
        </button>

        @if (lastOrderCode()) {
          <div class="p-3 rounded-[4px] bg-success/10 border border-success/30 text-xs text-success flex items-center justify-between gap-2">
            <span>{{ 'pos.combo.soldSuccess' | translate }}</span>
            <span class="font-mono font-bold">{{ lastOrderCode() }}</span>
          </div>
        }
      </div>
    </div>
  `,
})
export class PosComboTabComponent implements OnInit {
  private readonly reservationService = inject(ReservationService);
  private readonly ops = inject(CounterOpsService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly submitting = signal(false);
  readonly combos = signal<ComboItemDto[]>([]);
  private readonly qtyMap = signal<Record<number, number>>({});
  readonly lastOrderCode = signal<string | null>(null);

  customerName = '';
  reservationCode = '';
  payMethod = 'CASH';

  readonly selectedItems = computed(() =>
    this.combos()
      .map((c) => {
        const quantity = this.qtyMap()[c.id] ?? 0;
        return {
          comboId: c.id,
          name: c.name,
          quantity,
          subtotal: c.price * quantity,
        };
      })
      .filter((i) => i.quantity > 0),
  );

  readonly total = computed(() =>
    this.selectedItems().reduce((sum, i) => sum + i.subtotal, 0),
  );

  ngOnInit(): void {
    this.loadCombos();
  }

  loadCombos(): void {
    this.loading.set(true);
    this.loadError.set(null);
    this.reservationService
      .getCombos()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => {
          this.combos.set(list);
          this.loading.set(false);
        },
        error: (err) => {
          this.loadError.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  qtyOf(id: number): number {
    return this.qtyMap()[id] ?? 0;
  }

  changeQty(id: number, delta: number): void {
    this.qtyMap.update((m) => ({
      ...m,
      [id]: Math.max(0, Math.min(20, (m[id] ?? 0) + delta)),
    }));
  }

  submit(): void {
    if (this.selectedItems().length === 0) return;
    this.submitting.set(true);
    this.ops
      .sellComboAtCounter({
        items: this.selectedItems().map((i) => ({ comboId: i.comboId, quantity: i.quantity })),
        payMethod: this.payMethod,
        customerName: this.customerName.trim() || undefined,
        reservationCode: this.reservationCode.trim().toUpperCase() || undefined,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (order) => {
          this.submitting.set(false);
          this.lastOrderCode.set(order.orderCode);
          this.qtyMap.set({});
          this.customerName = '';
          this.reservationCode = '';
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('pos.combo.checkoutTitle'),
            message: `${this.translate.instant('pos.combo.soldSuccess')}: ${order.orderCode}`,
          });
        },
        error: (err) => {
          this.submitting.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.combo.checkoutTitle'),
            message: errorMessage(err),
          });
        },
      });
  }
}
