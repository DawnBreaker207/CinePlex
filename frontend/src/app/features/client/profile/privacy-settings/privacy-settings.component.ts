import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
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
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';
import { AuthStore } from '@core/auth/auth.store';
import { ToastService } from '@core/services/toast/toast.service';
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
  template: `
    <div class="space-y-8 p-6 sm:p-8">
      <!-- CHANGE PASSWORD -->
      <section class="space-y-3 max-w-md">
        <h3 class="text-base font-bold text-[var(--color-surface)] m-0">{{ 'privacy.changePasswordTitle' | translate }}</h3>
        <form [formGroup]="pwForm" (ngSubmit)="submitPassword()" class="space-y-3">
          <div>
            <label for="cur-pw" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'privacy.currentPassword' | translate }}</label>
            <input id="cur-pw" type="password" nz-input class="w-full rounded-xl" formControlName="currentPassword" />
          </div>
          <div>
            <label for="new-pw" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'privacy.newPassword' | translate }}</label>
            <input id="new-pw" type="password" nz-input class="w-full rounded-xl" formControlName="newPassword" />
          </div>
          <button nz-button nzType="primary" class="rounded-full px-5" dawnPreventDoubleClick [nzLoading]="savingPw()" [disabled]="pwForm.invalid || savingPw()" type="submit">
            {{ 'privacy.updatePasswordBtn' | translate }}
          </button>
        </form>
      </section>

      <!-- NOTIFICATION PREFERENCES -->
      <section class="space-y-3 pt-6 border-t border-[var(--color-border)] max-w-xl">
        <h3 class="text-base font-bold text-[var(--color-surface)] m-0">{{ 'privacy.notifTitle' | translate }}</h3>
        <div class="space-y-3">
          <div class="flex items-center justify-between gap-4">
            <span class="text-sm text-[var(--color-text-secondary)]">{{ 'privacy.bookingReminder' | translate }}</span>
            <nz-switch [(ngModel)]="prefs.bookingReminder" (ngModelChange)="savePrefs()" />
          </div>
          <div class="flex items-center justify-between gap-4">
            <span class="text-sm text-[var(--color-text-secondary)]">{{ 'privacy.marketingEmail' | translate }}</span>
            <nz-switch [(ngModel)]="prefs.marketingEmail" (ngModelChange)="savePrefs()" />
          </div>
          <div class="flex items-center justify-between gap-4">
            <span class="text-sm text-[var(--color-text-secondary)]">{{ 'privacy.promoPush' | translate }}</span>
            <nz-switch [(ngModel)]="prefs.promoPush" (ngModelChange)="savePrefs()" />
          </div>
        </div>
      </section>

      <!-- PAYMENT TRANSACTIONS -->
      <section class="space-y-3 pt-6 border-t border-[var(--color-border)]">
        <h3 class="text-base font-bold text-[var(--color-surface)] m-0">{{ 'privacy.txTitle' | translate }}</h3>
        <nz-table class="admin-dense-table" [nzData]="transactions()" [nzFrontPagination]="true" [nzPageSize]="5" [nzNoResult]="'privacy.txEmpty' | translate">
          <thead>
            <tr>
              <th>{{ 'privacy.txRef' | translate }}</th>
              <th>{{ 'refund.reservation' | translate }}</th>
              <th>{{ 'refund.method' | translate }}</th>
              <th>{{ 'common.status' | translate }}</th>
              <th class="text-right">{{ 'refund.amount' | translate }}</th>
              <th>{{ 'common.time' | translate }}</th>
            </tr>
          </thead>
          <tbody>
            @for (tx of transactions(); track tx.txnRef) {
              <tr>
                <td class="font-mono text-xs text-primary">{{ tx.txnRef }}</td>
                <td class="font-mono text-xs">{{ tx.reservationCode }}</td>
                <td><nz-tag nzColor="default" class="m-0 rounded-full text-xs">{{ tx.method }}</nz-tag></td>
                <td><nz-tag [nzColor]="tx.status === 'PAID' ? 'success' : (tx.status === 'FAILED' ? 'error' : 'default')" class="m-0 rounded-full text-xs">{{ tx.status }}</nz-tag></td>
                <td class="text-right tabular-nums font-semibold">{{ tx.amount | currencyFormat }}</td>
                <td class="text-xs tabular-nums text-[var(--color-muted)]">{{ tx.createdAt | date: 'dd/MM/yyyy HH:mm' }}</td>
              </tr>
            }
          </tbody>
        </nz-table>
      </section>

      <!-- DANGER ZONE: SELF-DELETE / ANONYMIZE (DECREE 13/2023) -->
      <section class="space-y-2 pt-6 border-t border-[var(--color-border)] max-w-xl">
        <h3 class="text-base font-bold text-danger m-0">{{ 'privacy.deleteTitle' | translate }}</h3>
        <p class="text-xs text-[var(--color-muted)] m-0">{{ 'privacy.deleteSubtitle' | translate }}</p>
        <button nz-button nzDanger class="rounded-full px-5 bg-transparent! border-danger/50! text-danger!" (click)="deleteModal.set(true)">
          <nz-icon nzType="delete" aria-hidden="true" /> {{ 'privacy.deleteBtn' | translate }}
        </button>
      </section>

      <nz-modal [nzVisible]="deleteModal()" [nzTitle]="'privacy.deleteTitle' | translate" [nzOkDanger]="true" [nzOkText]="'privacy.deleteBtn' | translate" [nzCancelText]="'common.cancel' | translate" [nzOkLoading]="deleting()" (nzOnCancel)="deleteModal.set(false)" (nzOnOk)="confirmDelete()">
        <ng-container *nzModalContent>
          <p class="text-sm text-[var(--color-text-secondary)] mb-3">{{ 'privacy.deleteConfirmHint' | translate }}</p>
          <input type="password" nz-input class="w-full rounded-xl" [(ngModel)]="deletePassword" [placeholder]="'privacy.currentPassword' | translate" />
        </ng-container>
      </nz-modal>
    </div>
  `,
})
export class PrivacySettingsComponent implements OnInit {
  private readonly http = inject(HttpClient);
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
    this.http.get<ApiRes<NotifPrefs>>(`${environment.apiUrl}/user/me/notification-preferences`)
      .pipe(map((r) => r.data), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (p) => { if (p) this.prefs = { ...p }; } });
    this.http.get<ApiRes<PaymentTxn[]>>(`${environment.apiUrl}/payment/me/transactions`)
      .pipe(map((r) => r.data ?? []), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (txs) => this.transactions.set(txs) });
  }

  submitPassword(): void {
    if (this.pwForm.invalid) return;
    this.savingPw.set(true);
    this.http.put<ApiRes<string>>(`${environment.apiUrl}/auth/password`, this.pwForm.getRawValue())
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
    this.http.put<ApiRes<NotifPrefs>>(`${environment.apiUrl}/user/me/notification-preferences`, this.prefs)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        error: (err) => this.toast.createNotification({ type: 'error', title: this.translate.instant('privacy.notifTitle'), message: errorMessage(err) }),
      });
  }

  confirmDelete(): void {
    if (!this.deletePassword) return;
    this.deleting.set(true);
    this.http.delete<ApiRes<string>>(`${environment.apiUrl}/user/me`, { body: { password: this.deletePassword } })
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
