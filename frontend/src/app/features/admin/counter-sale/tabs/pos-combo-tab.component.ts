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
  templateUrl: './pos-combo-tab.component.html',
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
