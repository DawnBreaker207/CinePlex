import {
  Component,
  computed,
  effect,
  inject,
  input,
  OnInit,
  signal,
  viewChild,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzLayoutModule } from 'ng-zorro-antd/layout';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzModalService } from 'ng-zorro-antd/modal';
import { Router } from '@angular/router';
import { StorageService } from '@core/services/storage/storage.service';
import { AuthStore } from '@core/auth/auth.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { SeatComponent } from '@features/client/reservation/components/seat/seat.component';
import { DetailFilmComponent } from '@features/client/reservation/components/detail-film/detail-film.component';
import { CurrencyPipe } from '@angular/common';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { ConfirmComponent } from '@features/client/reservation/components/confirm/confirm.component';
import { ComboComponent, ComboSelection } from '@features/client/reservation/components/combo/combo.component';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';
import { ReservationStore } from '@features/client/reservation/reservation.store';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { ReservationRequest } from '@domain/reservation/models/reservation.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ToastService } from '@core/services/toast/toast.service';

@Component({
  selector: 'app-reservation',
  imports: [
    NzIconModule,
    NzAlertModule,
    NzButtonModule,
    NzLayoutModule,
    SeatComponent,
    DetailFilmComponent,
    ComboComponent,
    ConfirmComponent,
    TranslatePipe,
    CurrencyPipe,
  ],
  templateUrl: './reservation.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService, CurrencyFormatPipe],
  host: { '(window:beforeunload)': 'onBeforeUnload($event)' },
})
export class ReservationComponent implements OnInit {
  confirmComponent = viewChild(ConfirmComponent);

  private authStore = inject(AuthStore);
  private showtimeStore = inject(ShowtimeStore);
  private theaterStore = inject(TheaterStore);
  private router = inject(Router);
  private modalService = inject(NzModalService);
  readonly seatStore = inject(SeatStore);
  readonly reservationStore = inject(ReservationStore);
  private readonly reservationService = inject(ReservationService);
  private readonly toast = inject(ToastService);
  private storageService = inject(StorageService);
  private translate = inject(TranslateService);
  private currencyFormat = inject(CurrencyFormatPipe);

  reservationId = input<string>('');
  showtimeId = input<string>('');

  readonly showtime = this.showtimeStore.selectedShowtime;
  readonly user = this.authStore.jwt;
  readonly theater = this.theaterStore.selectedTheater;
  // 4-step booking flow backed by real DB combos (BR-12):
  // 0 = Seat -> 1 = Combo -> 2 = Review & Voucher -> 3 = Payment.
  index = signal(0);
  steps = signal([0, 1, 2, 3]);
  readonly selectedPayment = signal<string>('vnpay');
  readonly combos = signal<ComboSelection[]>([]);
  readonly savingCombos = signal(false);
  readonly comboTotal = computed(() =>
    this.combos().reduce((sum, c) => sum + c.price * c.qty, 0),
  );

  onBeforeUnload(event: BeforeUnloadEvent) {
    if (this.reservationStore.submittingPayment()) return;
    if (this.seatStore.selectedSeats().length > 0) {
      event.preventDefault();
    }
  }

  constructor() {
    effect(() => {
      const step = this.index();
      this.reservationStore.setCheckoutStep(step >= 2, step === 3);
    });

    effect(() => {
      if (
        this.reservationStore.holdingSeats() &&
        !this.reservationStore.saving()
      ) {
        this.reservationStore.resetHolding();
        if (!this.reservationStore.error()) {
          this.index.set(1);
        }
      }
    });

    effect(() => {
      const currentShowtime = this.showtime();
      const reservationState =
        this.storageService.getItem<ReservationRequest>('reservationState');

      if (currentShowtime) {
        this.seatStore.initSeatMap({
          showtimeId: currentShowtime.id,
          userId: reservationState?.userId as number,
          reservationId: reservationState?.reservationId || null,
        });
      }
    });
  }

  ngOnInit() {
    const state = this.storageService.getItem<ReservationRequest & { theaterId: number }>('reservationState');
    const routeId = this.reservationId();
    if (!state || (!state.reservationId && !routeId)) {
      this.router.navigate(['/home']);
      return;
    }

    const reservationId = routeId || state.reservationId;

    if (!this.reservationStore.reservationId() && reservationId) {
      this.reservationStore.restore({ reservationId: reservationId });
    }

    this.theaterStore.loadTheater(state.theaterId);
    this.showtimeStore.loadShowtime(state.showtimeId);
  }

  onStepChange(newIndex: number) {
    const currentIndex = this.index();
    if (newIndex < currentIndex) {
      this.index.set(newIndex);
    }
  }

  onConfirm() {
    if (this.index() === 0) {
      if (this.reservationStore.holdingSeats()) return;
      this.reservationStore.holdSeats();
      return;
    }
    if (this.index() === 1) {
      this.saveCombosAndAdvance(this.combos());
      return;
    }
    if (this.index() === 2) {
      this.index.set(3);
    }
  }

  onCombosChanged(selections: ComboSelection[]) {
    this.combos.set(selections);
  }

  saveCombosAndAdvance(selections: ComboSelection[]) {
    this.combos.set(selections);
    const resId = this.reservationStore.reservationId();
    if (!resId) {
      this.index.set(2);
      return;
    }
    this.savingCombos.set(true);
    this.reservationService
      .saveReservationCombos(
        resId,
        selections.map((s) => ({ comboId: s.comboId, quantity: s.qty })),
      )
      .subscribe({
        next: () => {
          this.savingCombos.set(false);
          this.index.set(2);
        },
        error: () => {
          this.savingCombos.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('reservation.stepCombo'),
            message: 'Không thể lưu lựa chọn combo. Vui lòng thử lại.',
          });
        },
      });
  }

  onPay() {
    if (this.reservationStore.submittingPayment()) return;
    const discount = this.confirmComponent()?.appliedVoucher()?.discountAmount ?? 0;
    const grandTotal = Math.max(0, this.seatStore.totalPrice() + this.comboTotal() - discount);
    const chosenMethod = this.confirmComponent()?.radioValue || this.selectedPayment();
    this.selectedPayment.set(chosenMethod);
    this.modalService.confirm({
      nzTitle: this.translate.instant('reservation.payTitle'),
      nzContent: this.translate.instant('reservation.payContent', {
        amount: this.currencyFormat.transform(grandTotal),
        count: this.seatStore.selectSeatsCount(),
      }),
      nzOkText: this.translate.instant('reservation.payNow'),
      nzCancelText: this.translate.instant('common.cancel'),
      nzOnOk: () => {
        this.reservationStore.pay(
          chosenMethod,
          this.confirmComponent()?.appliedVoucher()?.code || undefined,
          this.comboTotal(),
        );
      },
    });
  }
}
