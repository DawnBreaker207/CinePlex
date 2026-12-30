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
  templateUrl: './offer-detail.component.html',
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
