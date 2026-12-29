import { formatClockTime, formatDate } from '@shared/utils/date.helper';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { LucideAngularModule } from 'lucide-angular';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzRadioModule } from 'ng-zorro-antd/radio';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ToastService } from '@core/services/ui/toast.service';
import { ShowtimeService } from '@domain/showtime/data-access/showtime.service';
import { SeatService } from '@domain/seat/data-access/seat.service';
import {
  ComboItemDto,
  CounterSaleRequest,
  ReservationService,
} from '@domain/reservation/data-access/reservation.service';
import { Showtime } from '@domain/showtime/models/showtime.model';
import { Seat } from '@domain/seat/models/seat.model';
import { Reservation } from '@domain/reservation/models/reservation.model';
import { SeatIconComponent } from '@shared/components/seat/seat.component';
import { TicketPrintSlipComponent } from '@shared/components/ticket-print-slip/ticket-print-slip.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import {
  calculatePosTotal,
  counterSeatClass,
  formatCounterDate,
  groupCounterSeats,
  groupShowtimesByMovie,
} from '../counter-sale.helpers';

@Component({
  selector: 'app-pos-tickets-tab',
  imports: [
    CommonModule,
    FormsModule,
    NzButtonModule,
    NzInputModule,
    LucideAngularModule,
    NzSpinModule,
    NzModalModule,
    NzRadioModule,
    SeatIconComponent,
    TicketPrintSlipComponent,
    CurrencyFormatPipe,
    TranslatePipe,
  ],
  templateUrl: './pos-tickets-tab.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:keydown.escape)': 'clearSelectedSeats()',
  },
})
export class PosTicketsTabComponent {
  private showtimeService = inject(ShowtimeService);
  private seatService = inject(SeatService);
  private reservationService = inject(ReservationService);
  private toast = inject(ToastService);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly theaterId = input<number | null>(null);
  readonly selectedDate = input<string>('');

  readonly showtimes = signal<Showtime[]>([]);
  readonly selectedShowtime = signal<Showtime | null>(null);
  readonly loadingShowtimes = signal(false);
  readonly loadingSeats = signal(false);
  readonly showtimesError = signal(false);
  readonly seatsError = signal(false);
  readonly submitting = signal(false);

  readonly seats = signal<Seat[]>([]);
  readonly selectedSeats = signal<Seat[]>([]);

  readonly combos = signal<ComboItemDto[]>([]);
  private readonly comboQtyMap = signal<Record<number, number>>({});
  readonly selectedCombos = computed(() =>
    this.combos()
      .map((c) => {
        const quantity = this.comboQtyMap()[c.id] ?? 0;
        return { comboId: c.id, name: c.name, quantity, subtotal: c.price * quantity };
      })
      .filter((i) => i.quantity > 0),
  );
  readonly comboTotal = computed(() =>
    this.selectedCombos().reduce((sum, i) => sum + i.subtotal, 0),
  );
  readonly lastComboLines = signal<string[]>([]);
  readonly lastCombinedTotal = signal<number | null>(null);

  customerName = '';
  customerPhone = '';
  voucherCode = '';
  private readonly _paymentMethod = signal<string>('CASH');
  get paymentMethod(): string {
    return this._paymentMethod();
  }
  set paymentMethod(val: string) {
    this._paymentMethod.set(val);
  }
  private readonly _cashGiven = signal<number>(0);
  get cashGiven(): number {
    return this._cashGiven();
  }
  set cashGiven(val: number) {
    this._cashGiven.set(Number(val) || 0);
  }

  readonly completedReservation = signal<Reservation | null>(null);
  readonly showSuccessModal = signal(false);

  readonly groupedSeats = computed(() => groupCounterSeats(this.seats()));
  readonly movieGroups = computed(() => groupShowtimesByMovie(this.showtimes()));

  readonly ticketTotal = computed(() => {
    const st = this.selectedShowtime();
    if (!st) return 0;
    const basePrice = st.price ?? 0;
    const vipPrice = st.vipPrice ?? basePrice;
    return calculatePosTotal(this.selectedSeats(), basePrice, vipPrice);
  });

  readonly totalPrice = computed(() => this.ticketTotal() + this.comboTotal());

  readonly changeDue = computed(() => {
    if (this._paymentMethod() !== 'CASH') return 0;
    return Math.max(0, this._cashGiven() - this.totalPrice());
  });

  formatTime = formatClockTime;
  formatDate = formatCounterDate;

  constructor() {
    this.reservationService
      .getCombos()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => this.combos.set(list ?? []),
        error: () => this.combos.set([]),
      });

    effect(() => {
      const theaterId = this.theaterId();
      const dateStr = this.selectedDate();
      this.selectedShowtime.set(null);
      this.seats.set([]);
      this.selectedSeats.set([]);
      if (theaterId && dateStr) {
        this.loadShowtimes(theaterId, dateStr);
      } else {
        this.showtimes.set([]);
      }
    });
  }

  clearSelectedSeats(): void {
    this.selectedSeats.set([]);
  }

  retryShowtimes(): void {
    const tId = this.theaterId();
    const dStr = this.selectedDate();
    if (tId && dStr) this.loadShowtimes(tId, dStr);
  }

  private loadShowtimes(theaterId: number, dateStr: string): void {
    this.loadingShowtimes.set(true);
    this.showtimesError.set(false);
    this.showtimeService
      .getShowtimeByTheater(theaterId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          const all = res.content || [];
          const filtered = all.filter((st) => {
            if (!st.showDate) return false;
            return formatDate(new Date(st.showDate)) === dateStr;
          });
          this.showtimes.set(filtered);
          this.loadingShowtimes.set(false);
        },
        error: () => {
          this.loadingShowtimes.set(false);
          this.showtimesError.set(true);
        },
      });
  }

  selectShowtime(st: Showtime): void {
    this.selectedShowtime.set(st);
    this.selectedSeats.set([]);
    this.loadSeats(st.id);
  }

  loadSeats(showtimeId: number): void {
    this.loadingSeats.set(true);
    this.seatsError.set(false);
    this.seatService
      .getSeatByShowtime(showtimeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (seats) => {
          this.seats.set(seats);
          this.loadingSeats.set(false);
        },
        error: () => {
          this.loadingSeats.set(false);
          this.seatsError.set(true);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.errLoadSeatsTitle'),
            message: this.translate.instant('pos.errLoadSeatsMsg'),
          });
        },
      });
  }

  toggleSeat(seat: Seat): void {
    if (seat.status === 'BOOKED' || seat.status === 'HOLD') {
      return;
    }
    const currentSelected = this.selectedSeats();
    const isAlreadySelected = currentSelected.some((s) => s.id === seat.id);
    if (isAlreadySelected) {
      this.selectedSeats.set(currentSelected.filter((s) => s.id !== seat.id));
    } else {
      if (currentSelected.length >= 8) {
        this.toast.createNotification({
          type: 'warning',
          title: this.translate.instant('pos.warnMaxSeatsTitle'),
          message: this.translate.instant('pos.warnMaxSeatsMsg'),
        });
        return;
      }
      this.selectedSeats.set([...currentSelected, seat]);
    }
  }

  isSeatSelected(seatId: number): boolean {
    return this.selectedSeats().some((s) => s.id === seatId);
  }

  getSeatClass(seat: Seat): string {
    return counterSeatClass(seat, this.isSeatSelected(seat.id));
  }

  iconVariant(cell: { span: number }, seat: Seat): 'single' | 'couple' | 'vip' {
    if (cell.span > 1) return 'couple';
    return seat.seatType === 'VIP' ? 'vip' : 'single';
  }

  removeSeat(seatId: number): void {
    this.selectedSeats.set(this.selectedSeats().filter((s) => s.id !== seatId));
  }

  comboQty(comboId: number): number {
    return this.comboQtyMap()[comboId] ?? 0;
  }

  changeComboQty(comboId: number, delta: number): void {
    this.comboQtyMap.update((m) => ({
      ...m,
      [comboId]: Math.max(0, Math.min(20, (m[comboId] ?? 0) + delta)),
    }));
  }

  clearSelection(): void {
    this.selectedSeats.set([]);
    this.comboQtyMap.set({});
    this.voucherCode = '';
  }

  setQuickCash(amount: number | 'exact'): void {
    this.cashGiven = amount === 'exact' ? this.totalPrice() : amount;
  }

  submitCounterSale(): void {
    const st = this.selectedShowtime();
    const selected = this.selectedSeats();

    if (!st || selected.length === 0) {
      this.toast.createNotification({
        type: 'warning',
        title: this.translate.instant('pos.warnIncompleteTitle'),
        message: this.translate.instant('pos.warnIncompleteMsg'),
      });
      return;
    }

    if (this.paymentMethod === 'CASH' && this.cashGiven > 0 && this.cashGiven < this.totalPrice()) {
      this.toast.createNotification({
        type: 'warning',
        title: this.translate.instant('pos.warnCashShortTitle'),
        message: this.translate.instant('pos.warnCashShortMsg'),
      });
      return;
    }

    const combosToSell = this.selectedCombos();
    const trimmedVoucher = this.voucherCode.trim().toUpperCase();
    const payload: CounterSaleRequest = {
      showtimeId: st.id,
      seatIds: selected.map((s) => s.id),
      paymentMethod: this.paymentMethod,
      customerName: this.customerName.trim() || this.translate.instant('pos.walkInCustomer'),
      customerPhone: this.customerPhone.trim() || undefined,
      voucherCode: trimmedVoucher || undefined,
      comboItems:
        combosToSell.length > 0
          ? combosToSell.map((i) => ({ comboId: i.comboId, quantity: i.quantity }))
          : undefined,
    };

    this.submitting.set(true);

    this.reservationService
      .counterSale(payload)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (reservation) => {
          const comboLines =
            reservation.comboOrder?.items.map((i) => `${i.name} × ${i.quantity}`) ?? [];
          const combinedTotal =
            (reservation.totalAmount ?? 0) +
            (reservation.comboOrder?.totalAmount ?? reservation.comboAmount ?? 0);
          const discountNote =
            reservation.discountAmount && reservation.discountAmount > 0
              ? ` (đã giảm ${reservation.discountAmount.toLocaleString('vi-VN')} đ)`
              : '';
          this.submitting.set(false);
          this.lastComboLines.set(comboLines);
          this.lastCombinedTotal.set(combinedTotal);
          this.completedReservation.set(reservation);
          this.showSuccessModal.set(true);
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('pos.successTitle'),
            message: `${this.translate.instant('pos.successCode')}: ${reservation.reservationCode}${comboLines.length > 0 ? ' (+ Combo)' : ''}${discountNote}`,
          });
          this.loadSeats(st.id);
          this.selectedSeats.set([]);
          this.comboQtyMap.set({});
          this.voucherCode = '';
        },
        error: (err) => {
          this.submitting.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.errSubmitTitle'),
            message: err?.message || this.translate.instant('pos.errSubmitMsg'),
          });
        },
      });
  }

  printThermalTicket(): void {
    window.print();
  }

  startNewSale(): void {
    this.showSuccessModal.set(false);
    this.completedReservation.set(null);
    this.lastComboLines.set([]);
    this.lastCombinedTotal.set(null);
    this.selectedSeats.set([]);
    this.comboQtyMap.set({});
    this.voucherCode = '';
    this.cashGiven = 0;
  }
}
