import {
  ChangeDetectionStrategy,
  Component,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import {
  FormBuilder,
  FormsModule,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { ToastService } from '@core/services/toast/toast.service';
import {
  AdminComboDto,
  AdminComboPayload,
} from '@domain/reservation/data-access/counter-ops.service';
import { markFormTouched } from '@shared/utils/form-utils';
import { CombosStore } from './combos.store';

@Component({
  selector: 'app-admin-combos',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    TranslatePipe,
    NzButtonModule,
    NzIconDirective,
    NzInputModule,
    NzInputNumberModule,
    NzModalModule,
    NzSwitchModule,
    NzTableModule,
    NzTagModule,
    AsyncViewComponent,
    PreventDoubleClickDirective,
    CurrencyFormatPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-dvh bg-[var(--color-bg-admin)] py-5 px-4 sm:px-6 lg:px-8 space-y-4">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3">
        <div>
          <h1 class="text-xl font-bold text-[var(--color-surface)] m-0">
            {{ 'admin.combo.manage' | translate }}
          </h1>
          <p class="mt-0.5 mb-0 text-xs text-[var(--color-muted)]">
            {{ 'admin.combo.subtitle' | translate }}
          </p>
        </div>
        <button
          nz-button
          nzType="primary"
          class="h-8 px-4 rounded-full text-xs font-semibold inline-flex items-center gap-1.5"
          (click)="openCreate()"
        >
          <nz-icon nzType="plus" nzTheme="outline" aria-hidden="true" />
          {{ 'admin.combo.addNew' | translate }}
        </button>
      </div>

      <!-- MINI KPI STRIP -->
      <div class="admin-kpi-strip">
        <div class="admin-kpi-chip">
          <span class="text-xs text-[var(--color-muted)]">{{ 'admin.kpi.total' | translate }}</span>
          <span class="text-lg font-bold tabular-nums text-[var(--color-surface)]">{{ store.combos().length }}</span>
        </div>
        <div class="admin-kpi-chip">
          <span class="text-xs text-[var(--color-muted)]">{{ 'admin.kpi.active' | translate }}</span>
          <span class="text-lg font-bold tabular-nums text-success">{{ store.activeCount() }}</span>
        </div>
        <div class="admin-kpi-chip">
          <span class="text-xs text-[var(--color-muted)]">{{ 'admin.kpi.inactive' | translate }}</span>
          <span class="text-lg font-bold tabular-nums text-[var(--color-text-secondary)]">{{ store.combos().length - store.activeCount() }}</span>
        </div>
      </div>

      <app-async-view
        [loading]="store.isLoading()"
        [error]="store.error()"
        [empty]="!store.isLoading() && !store.error() && store.combos().length === 0"
        [emptyText]="'admin.combo.empty' | translate"
        (retry)="store.load()"
      >
        <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] overflow-hidden px-4 pb-4 pt-3 space-y-3">
          <div class="flex flex-wrap items-center gap-2">
            <input
              nz-input
              class="w-full sm:w-72 rounded-xl"
              [placeholder]="'admin.combo.searchPlaceholder' | translate"
              [ngModel]="store.query()"
              (ngModelChange)="store.setQuery($event)"
            />
            <button
              nz-button
              nzType="default"
              class="h-8 px-3 rounded-full text-xs inline-flex items-center gap-1.5"
              (click)="store.load()"
            >
              <nz-icon nzType="reload" nzTheme="outline" aria-hidden="true" />
              {{ 'common.reload' | translate }}
            </button>
          </div>

          <nz-table
            class="admin-dense-table"
            [nzData]="store.filteredCombos()"
            [nzFrontPagination]="true"
            [nzPageSize]="10"
            [nzNoResult]="'admin.combo.empty' | translate"
          >
            <thead>
              <tr>
                <th>{{ 'admin.combo.code' | translate }}</th>
                <th>{{ 'common.name' | translate }}</th>
                <th class="text-right">{{ 'admin.combo.price' | translate }}</th>
                <th class="text-right">{{ 'admin.combo.sortOrder' | translate }}</th>
                <th>{{ 'common.status' | translate }}</th>
                <th class="text-right">{{ 'common.actions' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (item of store.filteredCombos(); track item.id) {
                <tr class="transition-colors">
                  <td>
                    <span class="bg-[var(--color-surface-elevated)] border border-[var(--color-border)] text-primary text-xs px-2 py-0.5 rounded font-mono font-semibold">
                      {{ item.code }}
                    </span>
                  </td>
                  <td>
                    <div class="font-semibold text-sm text-[var(--color-surface)]">{{ item.name }}</div>
                    @if (item.description) {
                      <div class="text-xs text-[var(--color-muted)] truncate max-w-md">{{ item.description }}</div>
                    }
                  </td>
                  <td class="text-right font-semibold tabular-nums text-[var(--color-surface)] whitespace-nowrap">
                    {{ item.price | currencyFormat }}
                  </td>
                  <td class="text-right tabular-nums text-[var(--color-text-secondary)]">
                    {{ item.sortOrder }}
                  </td>
                  <td>
                    <nz-tag [nzColor]="item.isActive ? 'success' : 'default'" class="m-0 rounded-full text-xs">
                      {{ (item.isActive ? 'admin.customers.active' : 'admin.customers.inactive') | translate }}
                    </nz-tag>
                  </td>
                  <td class="text-right whitespace-nowrap">
                    <div class="inline-flex items-center gap-2">
                      <nz-switch
                        nzSize="small"
                        [ngModel]="item.isActive"
                        [attr.aria-label]="item.name"
                        (ngModelChange)="toggleActive(item, $event)"
                      />
                      <button
                        type="button"
                        class="admin-action-btn"
                        [attr.aria-label]="'common.edit' | translate"
                        (click)="openEdit(item)"
                      >
                        <nz-icon nzType="edit" nzTheme="outline" aria-hidden="true" />
                      </button>
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      </app-async-view>

      <nz-modal
        [nzVisible]="modalVisible()"
        [nzTitle]="(editingId() ? 'admin.combo.editTitle' : 'admin.combo.addNew') | translate"
        [nzFooter]="modalFooter"
        (nzOnCancel)="closeModal()"
      >
        <ng-container *nzModalContent>
          <form [formGroup]="form" class="space-y-3 py-1">
            <div>
              <label for="combo-code" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
                {{ 'admin.combo.code' | translate }} *
              </label>
              <input
                id="combo-code"
                nz-input
                class="w-full rounded-xl font-mono uppercase"
                placeholder="COMBO-SOLO"
                formControlName="code"
              />
              @if (form.controls.code.touched && form.controls.code.invalid) {
                <p class="text-xs text-danger mt-1 mb-0">{{ 'admin.combo.validationError' | translate }}</p>
              }
            </div>
            <div>
              <label for="combo-name" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
                {{ 'common.name' | translate }} *
              </label>
              <input
                id="combo-name"
                nz-input
                class="w-full rounded-xl"
                formControlName="name"
              />
              @if (form.controls.name.touched && form.controls.name.invalid) {
                <p class="text-xs text-danger mt-1 mb-0">{{ 'admin.combo.validationError' | translate }}</p>
              }
            </div>
            <div>
              <label for="combo-desc" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
                {{ 'common.description' | translate }}
              </label>
              <textarea
                id="combo-desc"
                nz-input
                rows="2"
                class="w-full rounded-xl"
                formControlName="description"
              ></textarea>
            </div>
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label for="combo-price" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
                  {{ 'admin.combo.price' | translate }} (₫) *
                </label>
                <nz-input-number
                  id="combo-price"
                  class="w-full rounded-xl"
                  [nzMin]="1000"
                  [nzStep]="5000"
                  formControlName="price"
                />
                @if (form.controls.price.touched && form.controls.price.invalid) {
                  <p class="text-xs text-danger mt-1 mb-0">{{ 'admin.combo.validationError' | translate }}</p>
                }
              </div>
              <div>
                <label for="combo-sort" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">
                  {{ 'admin.combo.sortOrder' | translate }}
                </label>
                <nz-input-number
                  id="combo-sort"
                  class="w-full rounded-xl"
                  [nzMin]="0"
                  [nzMax]="9999"
                  formControlName="sortOrder"
                />
              </div>
            </div>
            <div class="flex items-center justify-between pt-1">
              <span class="text-xs font-semibold text-[var(--color-text-secondary)]">
                {{ 'admin.customers.active' | translate }}
              </span>
              <nz-switch formControlName="isActive" />
            </div>
          </form>
        </ng-container>
        <ng-template #modalFooter>
          <button nz-button nzType="default" class="rounded-full" (click)="closeModal()">
            {{ 'common.cancel' | translate }}
          </button>
          <button
            nz-button
            nzType="primary"
            class="rounded-full"
            dawnPreventDoubleClick
            [nzLoading]="store.submitting()"
            [disabled]="store.submitting()"
            (click)="save()"
          >
            {{ 'common.save' | translate }}
          </button>
        </ng-template>
      </nz-modal>
    </div>
  `,
})
export class AdminCombosComponent implements OnInit {
  readonly store = inject(CombosStore);
  private readonly fb = inject(FormBuilder);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly modalVisible = signal(false);
  readonly editingId = signal<number | null>(null);

  readonly form = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.maxLength(40)]],
    name: ['', [Validators.required, Validators.maxLength(120)]],
    description: [''],
    price: [79000, [Validators.required, Validators.min(1000)]],
    sortOrder: [0, [Validators.min(0), Validators.max(9999)]],
    isActive: [true],
  });

  ngOnInit(): void {
    this.store.load();
  }

  openCreate(): void {
    this.editingId.set(null);
    this.form.reset({
      code: '',
      name: '',
      description: '',
      price: 79000,
      sortOrder: this.store.combos().length,
      isActive: true,
    });
    this.modalVisible.set(true);
  }

  openEdit(item: AdminComboDto): void {
    this.editingId.set(item.id);
    this.form.reset({
      code: item.code,
      name: item.name,
      description: item.description ?? '',
      price: Number(item.price),
      sortOrder: item.sortOrder,
      isActive: item.isActive,
    });
    this.modalVisible.set(true);
  }

  closeModal(): void {
    this.modalVisible.set(false);
  }

  save(): void {
    if (this.form.invalid) {
      markFormTouched(this.form);
      return;
    }
    const v = this.form.getRawValue();
    const payload: AdminComboPayload = {
      code: v.code.trim().toUpperCase(),
      name: v.name.trim(),
      description: v.description.trim() || null,
      price: Number(v.price),
      sortOrder: Number(v.sortOrder) || 0,
      isActive: v.isActive,
    };
    this.store.save(
      this.editingId(),
      payload,
      () => {
        this.modalVisible.set(false);
        this.toast.createNotification({
          type: 'success',
          title: this.translate.instant('admin.combo.manage'),
          message: this.translate.instant('common.saveSuccess'),
        });
      },
      (msg) => {
        this.toast.createNotification({
          type: 'error',
          title: this.translate.instant('admin.combo.manage'),
          message: msg,
        });
      },
    );
  }

  toggleActive(item: AdminComboDto, active: boolean): void {
    this.store.toggleActive(item, active, (msg) => {
      this.toast.createNotification({
        type: 'error',
        title: this.translate.instant('admin.combo.manage'),
        message: msg,
      });
    });
  }
}
