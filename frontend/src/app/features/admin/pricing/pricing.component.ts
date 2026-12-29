import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzPopconfirmModule } from 'ng-zorro-antd/popconfirm';
import { forkJoin } from 'rxjs';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { ToastService } from '@core/services/ui/toast.service';
import { MerchandisingService, PricingQuoteDto, PricingRuleDto } from '@domain/merchandising/data-access/merchandising.service';
import { errorMessage } from '@shared/utils/error.helper';
import {
  PricingRuleModalComponent,
  PricingRulePayload,
} from './components/pricing-rule-modal/pricing-rule-modal.component';

@Component({
  selector: 'app-admin-pricing',
  imports: [
    FormsModule,
    TranslatePipe,
    NzButtonModule,
    LucideAngularModule,
    NzInputNumberModule,
    NzTableModule,
    NzTagModule,
    NzPopconfirmModule,
    AsyncViewComponent,
    PreventDoubleClickDirective,
    CurrencyFormatPipe,
    PricingRuleModalComponent,
  ],
  templateUrl: './pricing.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminPricingComponent implements OnInit {
  private readonly svc = inject(MerchandisingService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly seatTypes = ['NORMAL', 'VIP', 'COUPLE', 'WHEELCHAIR'];
  basePrices: Record<string, number> = { NORMAL: 75000, VIP: 110000, COUPLE: 180000, WHEELCHAIR: 75000 };
  previewShowtimeId = 1;

  readonly loading = signal(false);
  readonly savingBase = signal(false);
  readonly savingRule = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly rules = signal<PricingRuleDto[]>([]);
  readonly quote = signal<PricingQuoteDto | null>(null);
  readonly modalVisible = signal(false);
  readonly editingRule = signal<PricingRuleDto | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set(null);
    forkJoin({ base: this.svc.getBasePrices(), rules: this.svc.listRules() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ base, rules }) => {
          this.basePrices = { ...this.basePrices, ...base };
          this.rules.set(rules);
          this.loading.set(false);
        },
        error: (err) => { this.loadError.set(errorMessage(err)); this.loading.set(false); },
      });
  }

  saveBase(): void {
    this.savingBase.set(true);
    this.svc.updateBasePrices(this.basePrices).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (saved) => {
        this.basePrices = { ...this.basePrices, ...saved };
        this.savingBase.set(false);
        this.toast.createNotification({ type: 'success', title: this.translate.instant('admin.pricing.manage'), message: this.translate.instant('common.saveSuccess') });
      },
      error: (err) => {
        this.savingBase.set(false);
        this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.pricing.manage'), message: errorMessage(err) });
      },
    });
  }

  preview(): void {
    if (!this.previewShowtimeId) return;
    this.svc.quoteShowtime(this.previewShowtimeId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (q) => this.quote.set(q),
      error: (err) => this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.pricing.preview'), message: errorMessage(err) }),
    });
  }

  openCreateRule(): void {
    this.editingRule.set(null);
    this.modalVisible.set(true);
  }

  openEditRule(r: PricingRuleDto): void {
    this.editingRule.set(r);
    this.modalVisible.set(true);
  }

  saveRule(payload: PricingRulePayload): void {
    this.savingRule.set(true);
    const id = this.editingRule()?.id;
    (id ? this.svc.updateRule(id, payload) : this.svc.createRule(payload))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => { this.savingRule.set(false); this.modalVisible.set(false); this.load(); },
        error: (err) => {
          this.savingRule.set(false);
          this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.pricing.manage'), message: errorMessage(err) });
        },
      });
  }

  deleteRule(id: number): void {
    this.svc.deleteRule(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.load(),
      error: (err) => this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.pricing.manage'), message: errorMessage(err) }),
    });
  }
}
