import { TranslatePipe } from '@ngx-translate/core';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { VoucherService } from '@domain/voucher/data-access/voucher.service';
import { VoucherStore } from '@domain/voucher/data-access/voucher.store';
import { Voucher } from '@domain/voucher/models/voucher.model';
import { AuthService } from '@core/auth/auth.service';
import { CopyOnClickDirective } from '@shared/directives/copy-on-click.directive';
import { finalize } from 'rxjs';

@Component({
  selector: 'app-offer-detail',
  imports: [
    RouterLink,
    DatePipe,
    CurrencyPipe,
    NzIconModule,
    NzButtonModule,
    NzEmptyModule,
    CopyOnClickDirective,
    TranslatePipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="mx-auto w-full max-w-5xl px-4 pb-20 pt-8 sm:px-6 lg:px-8 text-[var(--color-surface)]">
      <nav class="mb-6" aria-label="Điều hướng">
        <a
          routerLink="/news"
          class="inline-flex items-center gap-2 text-sm font-semibold text-primary hover:underline"
        >
          <nz-icon nzType="arrow-left" aria-hidden="true" />
          <span>{{ 'news.back' | translate }}</span>
        </a>
      </nav>

      @if (loading()) {
        <div class="space-y-6">
          <div class="h-64 rounded-2xl bg-[var(--color-surface-elevated)] animate-pulse"></div>
          <div class="h-40 rounded-2xl bg-[var(--color-surface-elevated)] animate-pulse"></div>
        </div>
      } @else {
        @if (voucher(); as v) {
        <article class="space-y-10">
          <!-- Hero Offer Banner -->
          <div class="relative overflow-hidden rounded-2xl bg-[#0a0a0c] shadow-[0_18px_50px_rgba(17,17,21,0.12)] dark:shadow-[0_22px_56px_rgba(0,0,0,0.6)]">
            <img
              src="assets/posters/backdrop-3.jpg"
              [alt]="v.name"
              loading="eager"
              class="absolute inset-0 h-full w-full object-cover object-center opacity-55"
            />
            <div class="absolute inset-0 bg-gradient-to-r from-[#0a0a0c]/95 via-[#0a0a0c]/75 to-[#0a0a0c]/30"></div>
            <div class="relative z-10 p-7 sm:p-10 lg:p-12 flex flex-col md:flex-row md:items-end justify-between gap-6">
              <div class="space-y-3 max-w-xl">
                <span class="inline-flex items-center rounded-full bg-primary px-3 py-1 text-xs font-semibold text-white">
                  {{ 'news.offerBadge' | translate }}
                </span>
                <h1 class="text-2xl sm:text-4xl font-bold tracking-[-0.03em] text-white leading-tight m-0">
                  {{ v.name }}
                </h1>
                <p class="text-sm text-white/80 tabular-nums m-0">
                  {{ 'news.offerExpiry' | translate }} <strong class="text-white">{{ v.endAt | date: 'dd/MM/yyyy' }}</strong>
                </p>
              </div>

              <div class="shrink-0 text-left md:text-right">
                <span class="block text-xs font-semibold uppercase tracking-wider text-white/70">
                  {{ 'news.offerDiscount' | translate }}
                </span>
                <span class="text-3xl sm:text-4xl font-extrabold tabular-nums text-[#fb7185]">
                  −{{ v.discountValue | currency: 'VND' }}
                </span>
              </div>
            </div>
          </div>

          <!-- Code & Claim Action Bar -->
          <div class="rounded-2xl bg-[var(--color-surface-elevated)]/85 p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-5">
            <div class="space-y-1">
              <span class="text-xs font-semibold uppercase tracking-wider text-[var(--color-muted)]">
                {{ 'news.offerCode' | translate }}
              </span>
              <div class="flex items-center gap-2.5">
                <code class="font-mono text-xl sm:text-2xl font-extrabold text-[var(--color-surface)]">
                  {{ v.code }}
                </code>
                <button
                  nz-button
                  nzType="text"
                  [dawnCopyOnClick]="v.code"
                  [attr.aria-label]="'news.offerCopyAria' | translate"
                  class="rounded-full !text-[var(--color-muted)] hover:!text-[var(--color-surface)]"
                >
                  <nz-icon nzType="copy" aria-hidden="true" />
                </button>
              </div>
            </div>

            <div class="flex flex-wrap items-center gap-3">
              <button
                type="button"
                (click)="claim(v.code)"
                [disabled]="voucherStore.saving()"
                class="h-11 px-7 rounded-full bg-primary hover:bg-primary-dark text-white text-sm font-semibold border-0 cursor-pointer transition-colors disabled:opacity-50"
              >
                {{ 'news.offerClaim' | translate }}
              </button>
              <a
                routerLink="/showtimes"
                class="h-11 px-6 rounded-full bg-surface-card hover:bg-[var(--color-card-hover)] text-[var(--color-surface)] text-sm font-semibold inline-flex items-center gap-1.5 transition-colors"
              >
                <span>{{ 'news.bookNow' | translate }}</span>
                <nz-icon nzType="arrow-right" class="text-xs" aria-hidden="true" />
              </a>
            </div>
          </div>

          <!-- Conditions & How to use -->
          <section class="grid grid-cols-1 md:grid-cols-2 gap-8 border-t border-[var(--color-border)] pt-8">
            <div class="space-y-3">
              <h2 class="text-lg font-bold text-[var(--color-surface)] m-0">
                {{ 'news.offerConditions' | translate }}
              </h2>
              <ul class="space-y-2.5 text-sm text-[var(--color-text-secondary)] pl-5 m-0">
                <li>{{ 'news.offerCond1' | translate }}</li>
                <li>{{ 'news.offerCond2Prefix' | translate }} <strong class="text-[var(--color-surface)] tabular-nums">{{ v.endAt | date: 'dd/MM/yyyy' }}</strong>.</li>
                <li>{{ 'news.offerCond3' | translate }}</li>
              </ul>
            </div>

            <div class="space-y-3">
              <h2 class="text-lg font-bold text-[var(--color-surface)] m-0">
                {{ 'news.offerHowTo' | translate }}
              </h2>
              <ol class="space-y-2.5 text-sm text-[var(--color-text-secondary)] pl-5 m-0">
                <li>{{ 'news.offerStep1' | translate }}</li>
                <li>{{ 'news.offerStep2' | translate }}</li>
                <li>{{ 'news.offerStep3Prefix' | translate }} <code class="font-mono font-semibold text-primary dark:text-[#fb7185]">{{ v.code }}</code> {{ 'news.offerStep3Mid' | translate }} <strong>{{ 'news.offerStep3Bold' | translate }}</strong> {{ 'news.offerStep3Suffix' | translate }}</li>
              </ol>
            </div>
          </section>
        </article>
        } @else {
          <div class="py-20 text-center space-y-5">
            <nz-empty [nzNotFoundContent]="'news.offerNotFound' | translate" />
            <a
              routerLink="/news"
              class="h-11 px-7 rounded-full bg-primary hover:bg-primary-dark text-white text-sm font-semibold inline-flex items-center transition-colors"
            >
              {{ 'news.backToList' | translate }}
            </a>
          </div>
        }
      }
    </div>
  `,
})
export class OfferDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly voucherService = inject(VoucherService);
  readonly voucherStore = inject(VoucherStore);
  private readonly authService = inject(AuthService);

  readonly loading = signal(true);
  readonly vouchers = signal<Voucher[]>([]);
  readonly code = signal('');

  readonly voucher = computed(() => {
    const target = this.code().trim().toLowerCase();
    return this.vouchers().find((v) => v.code.toLowerCase() === target) ?? null;
  });

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      this.code.set(params.get('code') ?? '');
    });

    this.voucherService
      .getAll({ page: 0, size: 50 })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (page) => this.vouchers.set(page?.content ?? []),
        error: () => this.vouchers.set([]),
      });
  }

  claim(code: string): void {
    if (!this.authService.isAuthenticated()) {
      void this.router.navigate(['/login'], { queryParams: { returnUrl: `/news/offer/${code}` } });
      return;
    }
    this.voucherStore.claimVoucher(code);
  }
}
