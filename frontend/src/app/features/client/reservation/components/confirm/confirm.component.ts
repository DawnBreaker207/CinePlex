import {
  Component,
  computed,
  inject,
  input,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzRadioModule } from 'ng-zorro-antd/radio';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { FormsModule } from '@angular/forms';
import { CurrencyPipe, NgClass } from '@angular/common';
import { AuthStore } from '@core/auth/auth.store';
import { TranslatePipe } from '@ngx-translate/core';
import { VoucherStore } from '@domain/voucher/data-access/voucher.store';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';
import { ComboSelection } from '@features/client/reservation/components/combo/combo.component';

interface SuggestedVoucher {
  code: string;
  desc: string;
}

interface PaymentOption {
  value: string;
  label: string;
  desc?: string;
  icon?: string;
  alt: string;
  disabled?: boolean;
}

@Component({
  selector: 'app-confirm',
  imports: [
    NgClass,
    NzIconModule,
    FormsModule,
    NzRadioModule,
    NzButtonModule,
    NzInputModule,
    NzToolTipModule,
    CurrencyPipe,
    TranslatePipe,
  ],
  templateUrl: './confirm.component.html',
  styleUrl: './confirm.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConfirmComponent {
  private authStore = inject(AuthStore);
  readonly voucherStore = inject(VoucherStore);
  readonly seatStore = inject(SeatStore);
  user = this.authStore.jwt;
  readonly combos = input<ComboSelection[]>([]);
  readonly mode = input<'review' | 'payment' | 'all'>('all');
  readonly showReview = computed(() => this.mode() === 'all' || this.mode() === 'review');
  readonly showPayment = computed(() => this.mode() === 'all' || this.mode() === 'payment');
  readonly comboTotal = computed(() =>
    this.combos().reduce((sum, c) => sum + c.price * c.qty, 0),
  );
  radioValue = 'vnpay';
  voucherCode = '';

  constructor() {
    this.voucherStore.clearCalculation();
  }

  readonly suggestedVouchers: SuggestedVoucher[] = [
    { code: 'DAWN10', desc: 'voucher.suggest.10k' },
    { code: 'WEEKEND20', desc: 'voucher.suggest.20k' },
    { code: 'SAVE50', desc: 'voucher.suggest.15pct' },
  ];

  readonly paymentOptions: PaymentOption[] = [
    {
      value: 'vnpay',
      label: 'VNPAY QR',
      desc: 'confirm.pay.vnpayDesc',
      icon: 'assets/payment/vnpay.svg',
      alt: 'VNPAY',
    },
    {
      value: 'vietqr',
      label: 'VietQR (Chuyển khoản NH)',
      desc: 'Quét mã EMVCo VietQR qua mọi ứng dụng ngân hàng',
      icon: 'assets/payment/vietqr.svg',
      alt: 'VietQR',
    },
    {
      value: 'momo',
      label: 'confirm.pay.momo',
      icon: 'assets/payment/momo.svg',
      alt: 'MoMo',
    },
    {
      value: 'zalopay',
      label: 'confirm.pay.zalopay',
      icon: 'assets/payment/zalopay.svg',
      alt: 'ZaloPay',
      disabled: true,
    },
    {
      value: 'atm',
      label: 'confirm.pay.atm',
      desc: 'confirm.pay.atmDesc',
      icon: 'assets/payment/ic-card-vn.png',
      alt: 'ATM',
    },
    {
      value: 'visa',
      label: 'confirm.pay.visa',
      desc: 'confirm.pay.visaDesc',
      icon: 'assets/payment/visa.svg',
      alt: 'Visa',
    },
    {
      value: 'mock',
      label: 'confirm.pay.mock',
      desc: 'confirm.pay.mockDesc',
      alt: 'Mock',
    },
  ];

  readonly appliedVoucher = computed(() => this.voucherStore.calculateResult());
  readonly isValidatingVoucher = computed(() =>
    this.voucherStore.loadingDetails(),
  );
  readonly voucherError = computed(() => this.voucherStore.error());

  selectSuggested(code: string) {
    this.voucherCode = code;
    this.applyVoucher();
  }

  applyVoucher() {
    const code = this.voucherCode.trim();
    if (!code) return;
    this.voucherStore.clearError();
    this.voucherStore.calculateDiscount({
      code,
      total: this.seatStore.totalPrice() + this.comboTotal(),
    });
  }

  removeVoucher() {
    this.voucherCode = '';
    this.voucherStore.clearError();
    this.voucherStore.clearCalculation();
  }
}
