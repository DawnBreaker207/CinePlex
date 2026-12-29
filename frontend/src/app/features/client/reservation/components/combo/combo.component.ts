import {
  Component,
  ChangeDetectionStrategy,
  computed,
  inject,
  input,
  OnInit,
  output,
  signal,
} from '@angular/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { CurrencyPipe, NgClass } from '@angular/common';
import { TranslatePipe } from '@ngx-translate/core';
import {
  ComboItemDto,
  ReservationService,
} from '@domain/reservation/data-access/reservation.service';

export interface ComboSelection {
  comboId: number;
  name: string;
  price: number;
  qty: number;
}

@Component({
  selector: 'app-combo',
  imports: [NzButtonModule, NzIconModule, NzSpinModule, CurrencyPipe, NgClass, TranslatePipe],
  templateUrl: './combo.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ComboComponent implements OnInit {
  private readonly reservationService = inject(ReservationService);

  readonly initialSelections = input<ComboSelection[]>([]);
  readonly saving = input(false);
  readonly next = output<ComboSelection[]>();
  readonly changed = output<ComboSelection[]>();

  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly combos = signal<ComboItemDto[]>([]);
  private readonly qtyMap = signal<Record<number, number>>({});

  readonly selections = computed<ComboSelection[]>(() =>
    this.combos()
      .map((c) => ({
        comboId: c.id,
        name: c.name,
        price: c.price,
        qty: this.qtyMap()[c.id] ?? 0,
      }))
      .filter((s) => s.qty > 0),
  );

  readonly comboTotal = computed(() =>
    this.selections().reduce((sum, s) => sum + s.price * s.qty, 0),
  );

  ngOnInit(): void {
    const prefilled: Record<number, number> = {};
    for (const item of this.initialSelections()) {
      prefilled[item.comboId] = item.qty;
    }
    this.qtyMap.set(prefilled);

    this.reservationService.getCombos().subscribe({
      next: (list) => {
        this.combos.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Không thể tải danh sách combo bắp nước. Bạn có thể bỏ qua để tiếp tục.');
        this.loading.set(false);
      },
    });
  }

  qtyOf(comboId: number): number {
    return this.qtyMap()[comboId] ?? 0;
  }

  changeQty(comboId: number, delta: number): void {
    this.qtyMap.update((map) => {
      const next = Math.max(0, Math.min(20, (map[comboId] ?? 0) + delta));
      return { ...map, [comboId]: next };
    });
    this.changed.emit(this.selections());
  }

  skip(): void {
    this.qtyMap.set({});
    this.changed.emit([]);
    this.next.emit([]);
  }

  goNext(): void {
    this.next.emit(this.selections());
  }
}
