import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { forkJoin } from 'rxjs';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { ToastService } from '@core/services/toast/toast.service';
import { MerchandisingService, PricingQuoteDto, PricingRuleDto } from '@domain/merchandising/data-access/merchandising.service';
import { errorMessage } from '@shared/utils/error.helper';
import { markFormTouched } from '@shared/utils/form-utils';

@Component({
  selector: 'app-admin-pricing',
  imports: [
    FormsModule, ReactiveFormsModule, TranslatePipe, NzButtonModule, NzIconDirective,
    NzInputModule, NzInputNumberModule, NzModalModule, NzSelectModule, NzSwitchModule,
    NzTableModule, NzTagModule, AsyncViewComponent, PreventDoubleClickDirective, CurrencyFormatPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-dvh bg-[var(--color-bg-admin)] py-5 px-4 sm:px-6 lg:px-8 space-y-4">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3">
        <div>
          <h1 class="text-xl font-bold text-[var(--color-surface)] m-0">{{ 'admin.pricing.manage' | translate }}</h1>
          <p class="mt-0.5 mb-0 text-xs text-[var(--color-muted)]">{{ 'admin.pricing.subtitle' | translate }}</p>
        </div>
        <button nz-button nzType="primary" class="h-8 px-4 rounded-full text-xs font-semibold inline-flex items-center gap-1.5" (click)="openCreateRule()">
          <nz-icon nzType="plus" aria-hidden="true" /> {{ 'admin.pricing.addRule' | translate }}
        </button>
      </div>

      <app-async-view [loading]="loading()" [error]="loadError()" [empty]="false" (retry)="load()">
        <!-- BASE PRICES -->
        <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] p-4 space-y-3">
          <div class="flex items-center justify-between">
            <h2 class="text-sm font-bold text-[var(--color-surface)] m-0">{{ 'admin.pricing.baseTitle' | translate }}</h2>
            <button nz-button nzType="primary" nzSize="small" class="rounded-full px-4" dawnPreventDoubleClick [nzLoading]="savingBase()" (click)="saveBase()">
              {{ 'common.save' | translate }}
            </button>
          </div>
          <div class="grid grid-cols-2 lg:grid-cols-4 gap-3">
            @for (type of seatTypes; track type) {
              <div class="rounded-xl border border-[var(--color-border)] bg-[var(--color-surface-elevated)] p-3">
                <span class="block text-xs font-semibold text-[var(--color-muted)] mb-1">{{ type }}</span>
                <nz-input-number class="w-full" [nzMin]="1000" [nzStep]="5000" [(ngModel)]="basePrices[type]" />
              </div>
            }
          </div>
        </div>

        <!-- RULES TABLE -->
        <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] overflow-hidden px-4 pb-4 pt-3 mt-4 space-y-3">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h2 class="text-sm font-bold text-[var(--color-surface)] m-0">{{ 'admin.pricing.rulesTitle' | translate }}</h2>
            <div class="flex items-center gap-2">
              <nz-input-number class="w-36" [(ngModel)]="previewShowtimeId" [nzPlaceHolder]="'Showtime ID'" [nzMin]="1" />
              <button nz-button nzType="default" nzSize="small" class="rounded-full px-3" (click)="preview()">{{ 'admin.pricing.preview' | translate }}</button>
            </div>
          </div>

          @if (quote(); as q) {
            <div class="grid grid-cols-2 lg:grid-cols-4 gap-2 p-3 rounded-xl bg-primary/5 border border-primary/20">
              @for (item of q.quotes; track item.seatType) {
                <div class="text-xs">
                  <div class="font-semibold text-[var(--color-muted)]">{{ item.seatType }}</div>
                  <div class="text-base font-bold tabular-nums text-primary">{{ item.finalPrice | currencyFormat }}</div>
                </div>
              }
            </div>
          }

          <nz-table class="admin-dense-table" [nzData]="rules()" [nzFrontPagination]="true" [nzPageSize]="10" [nzNoResult]="'admin.pricing.emptyRules' | translate">
            <thead>
              <tr>
                <th>{{ 'common.name' | translate }}</th>
                <th>{{ 'admin.pricing.condition' | translate }}</th>
                <th class="text-right">{{ 'admin.pricing.adjustment' | translate }}</th>
                <th class="text-right">{{ 'admin.pricing.priority' | translate }}</th>
                <th>{{ 'common.status' | translate }}</th>
                <th class="text-right">{{ 'common.actions' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (r of rules(); track r.id) {
                <tr>
                  <td class="font-semibold text-sm text-[var(--color-surface)]">{{ r.name }}</td>
                  <td class="text-xs tabular-nums text-[var(--color-text-secondary)]">
                    {{ r.specificDate || (r.dayOfWeek ? 'DOW ' + r.dayOfWeek : 'Mọi ngày') }}
                    @if (r.startTime || r.endTime) { · {{ r.startTime || '00:00' }}–{{ r.endTime || '23:59' }} }
                  </td>
                  <td class="text-right font-mono font-semibold text-xs whitespace-nowrap" [class]="r.adjustValue >= 0 ? 'text-primary' : 'text-success'">
                    {{ r.adjustValue >= 0 ? '+' : '' }}{{ r.adjustKind === 'PERCENT' ? r.adjustValue + '%' : (r.adjustValue | currencyFormat) }}
                  </td>
                  <td class="text-right tabular-nums text-xs">{{ r.priority }}</td>
                  <td>
                    <nz-tag [nzColor]="r.active ? 'success' : 'default'" class="m-0 rounded-full text-xs">
                      {{ (r.active ? 'admin.customers.active' : 'admin.customers.inactive') | translate }}
                    </nz-tag>
                  </td>
                  <td class="text-right whitespace-nowrap">
                    <div class="inline-flex items-center gap-1">
                      <button type="button" class="admin-action-btn" (click)="openEditRule(r)"><nz-icon nzType="edit" aria-hidden="true" /></button>
                      <button type="button" class="admin-action-btn admin-action-btn-danger" dawnPreventDoubleClick (click)="deleteRule(r.id)"><nz-icon nzType="delete" aria-hidden="true" /></button>
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      </app-async-view>

      <nz-modal [nzVisible]="modalVisible()" [nzTitle]="(editingId() ? 'admin.pricing.editRule' : 'admin.pricing.addRule') | translate" [nzFooter]="footer" (nzOnCancel)="modalVisible.set(false)">
        <ng-container *nzModalContent>
          <form [formGroup]="form" class="space-y-3">
            <div>
              <label for="pr-name" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'common.name' | translate }} *</label>
              <input id="pr-name" nz-input class="w-full rounded-xl" formControlName="name" />
            </div>
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label for="pr-kind" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'common.type' | translate }}</label>
                <nz-select id="pr-kind" class="w-full" formControlName="adjustKind">
                  <nz-option nzValue="FIXED" nzLabel="FIXED (₫)" />
                  <nz-option nzValue="PERCENT" nzLabel="PERCENT (%)" />
                </nz-select>
              </div>
              <div>
                <label for="pr-val" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'admin.pricing.adjustment' | translate }} *</label>
                <nz-input-number id="pr-val" class="w-full rounded-xl" formControlName="adjustValue" />
              </div>
            </div>
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label for="pr-dow" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">Day of week (1–7)</label>
                <nz-input-number id="pr-dow" class="w-full rounded-xl" [nzMin]="1" [nzMax]="7" formControlName="dayOfWeek" />
              </div>
              <div>
                <label for="pr-date" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">Specific date</label>
                <input id="pr-date" type="date" nz-input class="w-full rounded-xl" formControlName="specificDate" />
              </div>
            </div>
            <div class="grid grid-cols-3 gap-2">
              <div>
                <label for="pr-st" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">Start</label>
                <input id="pr-st" type="time" nz-input class="w-full rounded-xl" formControlName="startTime" />
              </div>
              <div>
                <label for="pr-et" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">End</label>
                <input id="pr-et" type="time" nz-input class="w-full rounded-xl" formControlName="endTime" />
              </div>
              <div>
                <label for="pr-prio" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'admin.pricing.priority' | translate }}</label>
                <nz-input-number id="pr-prio" class="w-full rounded-xl" [nzMin]="0" formControlName="priority" />
              </div>
            </div>
            <div class="flex items-center justify-between pt-1">
              <span class="text-xs font-semibold text-[var(--color-text-secondary)]">{{ 'admin.customers.active' | translate }}</span>
              <nz-switch formControlName="active" />
            </div>
          </form>
        </ng-container>
        <ng-template #footer>
          <button nz-button nzType="default" class="rounded-full" (click)="modalVisible.set(false)">{{ 'common.cancel' | translate }}</button>
          <button nz-button nzType="primary" class="rounded-full" dawnPreventDoubleClick [nzLoading]="savingRule()" (click)="saveRule()">{{ 'common.save' | translate }}</button>
        </ng-template>
      </nz-modal>
    </div>
  `,
})
export class AdminPricingComponent implements OnInit {
  private readonly svc = inject(MerchandisingService);
  private readonly fb = inject(FormBuilder);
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
  readonly editingId = signal<number | null>(null);

  readonly form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(255)]],
    adjustKind: ['FIXED' as 'FIXED' | 'PERCENT', Validators.required],
    adjustValue: [20000, Validators.required],
    dayOfWeek: [null as number | null],
    specificDate: [null as string | null],
    startTime: [null as string | null],
    endTime: [null as string | null],
    priority: [100, Validators.required],
    active: [true],
  });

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
    this.editingId.set(null);
    this.form.reset({ name: '', adjustKind: 'FIXED', adjustValue: 20000, dayOfWeek: null, specificDate: null, startTime: null, endTime: null, priority: 100, active: true });
    this.modalVisible.set(true);
  }

  openEditRule(r: PricingRuleDto): void {
    this.editingId.set(r.id);
    this.form.reset({ ...r });
    this.modalVisible.set(true);
  }

  saveRule(): void {
    if (this.form.invalid) { markFormTouched(this.form); return; }
    const v = this.form.getRawValue();
    const payload = {
      name: (v.name ?? '').trim(),
      adjustKind: v.adjustKind ?? 'FIXED',
      adjustValue: Number(v.adjustValue ?? 0),
      dayOfWeek: v.dayOfWeek || null,
      specificDate: v.specificDate || null,
      startTime: v.startTime || null,
      endTime: v.endTime || null,
      priority: Number(v.priority ?? 100),
      active: Boolean(v.active),
    };
    this.savingRule.set(true);
    const id = this.editingId();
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
