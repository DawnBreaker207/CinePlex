import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, Router } from '@angular/router';
import { CurrencyPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval, Subject, switchMap, takeUntil } from 'rxjs';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { CopyOnClickDirective } from '@shared/directives/copy-on-click.directive';

@Component({
  selector: 'app-vietqr-checkout',
  imports: [CurrencyPipe, NzButtonModule, NzSpinModule, NzIconModule, CopyOnClickDirective, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="max-w-lg mx-auto px-4 py-12 sm:py-16 text-[var(--color-surface)]">
      <!-- Open Header matching Reservation / Confirm -->
      <div class="pb-6 mb-8 border-b border-[var(--color-border)] flex items-center gap-3.5">
        <div class="w-11 h-11 rounded-full bg-primary/12 text-primary flex items-center justify-center shrink-0">
          <nz-icon nzType="qrcode" class="text-xl" aria-hidden="true" />
        </div>
        <div>
          <h1 class="text-xl sm:text-2xl font-bold tracking-[-0.02em] text-[var(--color-surface)] m-0 leading-tight">
            {{ 'vietqr.title' | translate }}
          </h1>
          <p class="text-xs sm:text-sm text-[var(--color-muted)] m-0 mt-1">
            {{ 'vietqr.subtitle' | translate }}
          </p>
        </div>
      </div>

      @if (loading()) {
        <div class="flex flex-col items-center justify-center gap-3 py-14">
          <nz-spin nzSimple />
          <span class="text-xs text-[var(--color-text-secondary)]">{{ 'vietqr.loading' | translate }}</span>
        </div>
      } @else if (error()) {
        <div class="text-center py-8 space-y-5">
          <p role="alert" class="text-danger text-sm font-medium m-0">{{ error() }}</p>
          <div class="flex flex-wrap justify-center gap-3">
            @if (sessionExpired()) {
              <button nz-button nzType="primary" class="h-11 rounded-full px-6 font-semibold" (click)="goToLogin()">
                {{ 'vietqr.reLogin' | translate }}
              </button>
            }
            <button nz-button nzType="default" class="h-11 rounded-full px-6 font-medium" (click)="goHome()">
              {{ 'vietqr.goHome' | translate }}
            </button>
          </div>
        </div>
      } @else {
        <div class="flex flex-col items-center gap-6 text-center">
          @if (qrDataUrl()) {
            <div class="bg-white rounded-2xl p-4 shadow-[0_12px_36px_rgba(17,17,21,0.08)] dark:shadow-[0_12px_36px_rgba(0,0,0,0.45)]">
              <img
                [src]="qrDataUrl()"
                [alt]="'vietqr.qrAlt' | translate"
                class="w-60 h-60 sm:w-64 sm:h-64 block object-contain"
              />
            </div>
          }

          <div class="w-full rounded-2xl bg-[var(--color-surface-elevated)] p-5 space-y-3">
            <div class="flex items-center justify-between text-sm">
              <span class="text-[var(--color-text-secondary)]">{{ 'vietqr.amount' | translate }}</span>
              <span class="text-2xl font-extrabold tabular-nums text-primary">
                {{ amount() | currency:'VND':'symbol':'1.0-0':'vi' }}
              </span>
            </div>
            <div class="h-px bg-[var(--color-border)]"></div>
            <div class="flex items-center justify-between text-sm gap-2">
              <span class="text-[var(--color-text-secondary)] shrink-0">{{ 'vietqr.memo' | translate }}</span>
              <div class="flex items-center gap-1.5 min-w-0">
                <code class="font-mono font-semibold text-xs sm:text-sm px-3 py-1 rounded-full bg-surface-card truncate">
                  {{ txnRef() }}
                </code>
                <button
                  nz-button
                  nzSize="small"
                  nzType="text"
                  [dawnCopyOnClick]="txnRef()"
                  [attr.aria-label]="'vietqr.copyAria' | translate"
                  class="shrink-0 !text-[var(--color-muted)] hover:!text-[var(--color-surface)]"
                >
                  <nz-icon nzType="copy" aria-hidden="true" />
                </button>
              </div>
            </div>
          </div>

          <p class="text-xs text-[var(--color-muted)] m-0 leading-relaxed">
            {{ 'vietqr.pollNote' | translate }}
          </p>

          <div class="w-full flex flex-col sm:flex-row gap-3 pt-1">
            <button
              nz-button
              nzType="primary"
              class="flex-1 h-11 rounded-full font-semibold text-sm"
              (click)="checkNow()"
              [nzLoading]="checking()"
            >
              {{ 'vietqr.paidBtn' | translate }}
            </button>
            <button
              nz-button
              nzType="default"
              class="h-11 rounded-full font-medium text-sm px-6"
              (click)="goBack()"
            >
              {{ 'vietqr.cancelBtn' | translate }}
            </button>
          </div>
        </div>
      }
    </div>
  `,
})
export class VietQrCheckoutComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  readonly txnRef = signal('');
  readonly reservationId = signal('');
  readonly amount = signal(0);
  readonly qrDataUrl = signal('');
  readonly loading = signal(true);
  readonly checking = signal(false);
  readonly sessionExpired = signal(false);
  readonly error = signal<string | null>(null);
  private readonly stopPolling$ = new Subject<void>();

  ngOnInit(): void {
    const q = this.route.snapshot.queryParamMap;
    const txnRef = q.get('txnRef') ?? '';
    const reservationId = q.get('reservationId') ?? '';
    const amount = Number(q.get('amount') ?? 0);
    this.txnRef.set(txnRef);
    this.reservationId.set(reservationId);
    this.amount.set(Number.isFinite(amount) ? amount : 0);

    if (!txnRef || amount <= 0) {
      this.error.set(this.translate.instant('vietqr.missingInfo'));
      this.loading.set(false);
      return;
    }

    const base = getRuntimeConfig().apiUrl;
    this.http
      .get<ApiRes<{ payload: string; qrDataUrl: string }>>(`${base}/payment/vietqr/qr`, {
        params: { txnRef, amount: String(amount) },
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.qrDataUrl.set(res?.data?.qrDataUrl ?? '');
          this.loading.set(false);
          this.startPolling();
        },
        error: (err: { status?: number }) => {
          if (err?.status === 401 || err?.status === 403) {
            this.sessionExpired.set(true);
            this.error.set(this.translate.instant('vietqr.sessionExpired'));
          } else {
            this.error.set(this.translate.instant('vietqr.createError'));
          }
          this.loading.set(false);
        },
      });
  }

  private startPolling(): void {
    if (!this.reservationId()) return;
    const base = getRuntimeConfig().apiUrl;
    interval(5000)
      .pipe(
        takeUntil(this.stopPolling$),
        takeUntilDestroyed(this.destroyRef),
        switchMap(() =>
          this.http.post<ApiRes<string>>(`${base}/payment/re-check/VIETQR/${encodeURIComponent(this.reservationId())}`, {}),
        ),
      )
      .subscribe({
        next: (res) => {
          if (res?.data === 'PAID') {
            this.stopPolling$.next();
            this.router.navigate(['/paymentResult'], {
              queryParams: { status: 'success', reservationId: this.reservationId() },
            });
          }
        },
        error: (err: { status?: number }) => {
          if (err?.status === 401 || err?.status === 403) {
            this.stopPolling$.next();
            this.sessionExpired.set(true);
            this.error.set(this.translate.instant('vietqr.sessionExpired'));
          }
        },
      });
  }

  checkNow(): void {
    if (!this.reservationId()) return;
    this.checking.set(true);
    const base = getRuntimeConfig().apiUrl;
    this.http
      .post<ApiRes<string>>(`${base}/payment/re-check/VIETQR/${encodeURIComponent(this.reservationId())}`, {})
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.checking.set(false);
          if (res?.data === 'PAID') {
            this.stopPolling$.next();
            this.router.navigate(['/paymentResult'], {
              queryParams: { status: 'success', reservationId: this.reservationId() },
            });
          }
        },
        error: (err: { status?: number }) => {
          this.checking.set(false);
          if (err?.status === 401 || err?.status === 403) {
            this.stopPolling$.next();
            this.sessionExpired.set(true);
            this.error.set(this.translate.instant('vietqr.sessionExpired'));
          }
        },
      });
  }

  goToLogin(): void {
    this.stopPolling$.next();
    void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
  }

  goBack(): void {
    this.router.navigate(['/home']);
  }

  goHome(): void {
    this.router.navigate(['/home']);
  }
}
