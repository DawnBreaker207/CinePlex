import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { AccountSecurityApiService } from '@domain/auth/data-access/account-security.service';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { map } from 'rxjs';
import { AuthStore } from '@core/auth/auth.store';
import { ToastService } from '@core/services/ui/toast.service';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { errorMessage } from '@shared/utils/error.helper';

interface NotifPrefs {
  marketingEmail: boolean;
  promoPush: boolean;
  bookingReminder: boolean;
}

interface PaymentTxn {
  txnRef: string;
  reservationCode: string;
  amount: number;
  method: string;
  status: string;
  paidAt: string | null;
  createdAt: string;
}

@Component({
  selector: 'app-privacy-settings',
  imports: [
    DatePipe, FormsModule, ReactiveFormsModule, TranslatePipe,
    NzButtonModule, NzIconDirective, NzInputModule, NzModalModule,
    NzSwitchModule, NzTableModule, NzTagModule,
    PreventDoubleClickDirective, CurrencyFormatPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './privacy-settings.component.html',
})
export class PrivacySettingsComponent implements OnInit {
  private readonly accountApi = inject(AccountSecurityApiService);
  private readonly fb = inject(FormBuilder);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly authStore = inject(AuthStore);
  private readonly destroyRef = inject(DestroyRef);

  prefs: NotifPrefs = { marketingEmail: false, promoPush: false, bookingReminder: true };
  readonly transactions = signal<PaymentTxn[]>([]);
  readonly savingPw = signal(false);
  readonly deleteModal = signal(false);
  readonly deleting = signal(false);
  deletePassword = '';

  readonly pwForm = this.fb.nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8)]],
  });

  ngOnInit(): void {
    this.accountApi.getNotificationPreferences<NotifPrefs>()
      .pipe(map((r) => r.data), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (p) => { if (p) this.prefs = { ...p }; } });
    this.accountApi.getPaymentTransactions<PaymentTxn>()
      .pipe(map((r) => r.data ?? []), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (txs) => this.transactions.set(txs) });
  }

  submitPassword(): void {
    if (this.pwForm.invalid) return;
    this.savingPw.set(true);
    this.accountApi.changePassword(this.pwForm.getRawValue())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.savingPw.set(false);
          this.pwForm.reset();
          this.toast.createNotification({ type: 'success', title: this.translate.instant('privacy.changePasswordTitle'), message: this.translate.instant('common.saveSuccess') });
        },
        error: (err) => {
          this.savingPw.set(false);
          this.toast.createNotification({ type: 'error', title: this.translate.instant('privacy.changePasswordTitle'), message: errorMessage(err) });
        },
      });
  }

  savePrefs(): void {
    this.accountApi.updateNotificationPreferences(this.prefs)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        error: (err) => this.toast.createNotification({ type: 'error', title: this.translate.instant('privacy.notifTitle'), message: errorMessage(err) }),
      });
  }

  confirmDelete(): void {
    if (!this.deletePassword) return;
    this.deleting.set(true);
    this.accountApi.deleteAccount(this.deletePassword)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.deleting.set(false);
          this.deleteModal.set(false);
          this.authStore.logout();
        },
        error: (err) => {
          this.deleting.set(false);
          this.toast.createNotification({ type: 'error', title: this.translate.instant('privacy.deleteTitle'), message: errorMessage(err) });
        },
      });
  }
}
