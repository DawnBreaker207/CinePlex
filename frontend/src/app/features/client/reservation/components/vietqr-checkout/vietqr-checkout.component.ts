import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { VietQrApiService } from '@domain/payment/data-access/vietqr.service';
import { ActivatedRoute, Router } from '@angular/router';
import { CurrencyPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval, Subject, switchMap, takeUntil } from 'rxjs';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { CopyOnClickDirective } from '@shared/directives/copy-on-click.directive';

@Component({
  selector: 'app-vietqr-checkout',
  imports: [CurrencyPipe, NzButtonModule, NzSpinModule, NzIconModule, CopyOnClickDirective, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './vietqr-checkout.component.html',
})
export class VietQrCheckoutComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly vietQrApi = inject(VietQrApiService);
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

    this.vietQrApi
      .createQr(txnRef, amount)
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
    interval(5000)
      .pipe(
        takeUntil(this.stopPolling$),
        takeUntilDestroyed(this.destroyRef),
        switchMap(() => this.vietQrApi.recheck(this.reservationId())),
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
    this.vietQrApi
      .recheck(this.reservationId())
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
