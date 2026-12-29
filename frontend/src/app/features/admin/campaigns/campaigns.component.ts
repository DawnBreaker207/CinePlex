import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzDatePickerModule } from 'ng-zorro-antd/date-picker';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzPopconfirmModule } from 'ng-zorro-antd/popconfirm';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { LucideAngularModule } from 'lucide-angular';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { CampaignDto, MerchandisingService } from '@domain/merchandising/data-access/merchandising.service';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';
import { markFormTouched } from '@shared/utils/form-utils';

@Component({
  selector: 'app-admin-campaigns',
  imports: [
    DatePipe, FormsModule, ReactiveFormsModule, TranslatePipe, NzButtonModule, NzDatePickerModule,
    NzFormModule, NzInputModule, NzInputNumberModule, NzPopconfirmModule, NzSwitchModule, NzTableModule,
    NzTagModule, LucideAngularModule, AdminDrawerShellComponent, AsyncViewComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div [class]="embedded() ? 'space-y-4' : 'admin-page space-y-5'">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3">
        @if (!embedded()) {
          <div>
            <div class="flex items-baseline gap-2.5 flex-wrap">
              <h1 class="m-0">{{ 'admin.campaign.manage' | translate }}</h1>
              <span class="text-sm font-medium text-[var(--color-muted)] tabular-nums">{{ campaigns().length }}</span>
            </div>
            <p class="mt-1 mb-0 text-sm text-[var(--color-muted)]">{{ 'admin.campaign.subtitle' | translate }}</p>
          </div>
        } @else {
          <span class="text-sm text-[var(--color-muted)] tabular-nums">{{ campaigns().length }} {{ 'admin.campaign.manage' | translate }}</span>
        }
        <button nz-button nzType="primary" class="inline-flex items-center gap-1.5 shrink-0" (click)="openCreate()">
          <i-lucide name="plus" [size]="15" [strokeWidth]="2" aria-hidden="true" />
          <span>{{ 'admin.campaign.addNew' | translate }}</span>
        </button>
      </div>

      <app-async-view [loading]="loading()" [error]="loadError()" [empty]="!loading() && !loadError() && campaigns().length === 0" [emptyText]="'admin.campaign.empty' | translate" (retry)="load()">
        <div class="admin-surface overflow-hidden">
          <div class="px-4 py-3.5 border-b border-[var(--color-border)] flex flex-wrap items-center justify-between gap-3">
            <ng-template #campSearchIcon>
              <i-lucide name="search" [size]="15" [strokeWidth]="1.75" class="text-[var(--color-muted)]" aria-hidden="true" />
            </ng-template>
            <nz-input-group [nzPrefix]="campSearchIcon" class="w-full sm:w-80">
              <input nz-input [placeholder]="'common.search' | translate" [ngModel]="query()" (ngModelChange)="query.set($event)" />
            </nz-input-group>
            <button nz-button nzType="default" class="inline-flex items-center gap-1.5" (click)="load()">
              <i-lucide name="refresh-cw" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
              <span>{{ 'common.reload' | translate }}</span>
            </button>
          </div>

          <div class="overflow-x-auto">
            <nz-table class="admin-dense-table" [nzData]="filteredCampaigns()" [nzFrontPagination]="true" [nzPageSize]="10">
              <thead>
                <tr>
                  <th>{{ 'common.name' | translate }}</th>
                  <th>{{ 'admin.campaign.window' | translate }}</th>
                  <th class="text-right">{{ 'admin.campaign.perUserLimit' | translate }}</th>
                  <th>{{ 'common.status' | translate }}</th>
                  <th class="text-right">{{ 'common.actions' | translate }}</th>
                </tr>
              </thead>
              <tbody>
                @for (c of filteredCampaigns(); track c.id) {
                  <tr>
                    <td>
                      <div class="font-medium text-[var(--color-surface)]">{{ c.name }}</div>
                      @if (c.description) {
                        <div class="text-xs text-[var(--color-muted)] truncate max-w-md mt-0.5">{{ c.description }}</div>
                      }
                    </td>
                    <td class="tabular-nums text-[var(--color-text-secondary)] whitespace-nowrap">
                      {{ c.startsAt | date: 'dd/MM/yyyy HH:mm' }} → {{ c.endsAt | date: 'dd/MM/yyyy HH:mm' }}
                    </td>
                    <td class="text-right tabular-nums text-[var(--color-text-secondary)]">{{ c.perUserLimit }}</td>
                    <td>
                      <nz-tag [nzColor]="c.liveNow ? 'success' : (c.active ? 'warning' : 'default')" class="m-0">
                        {{ c.liveNow ? ('admin.campaign.live' | translate) : (c.active ? ('admin.campaign.scheduled' | translate) : ('admin.customers.inactive' | translate)) }}
                      </nz-tag>
                    </td>
                    <td class="text-right whitespace-nowrap">
                      <div class="inline-flex items-center gap-1">
                        <button type="button" class="admin-action-btn" [attr.aria-label]="'common.edit' | translate" (click)="openEdit(c)">
                          <i-lucide name="pencil" [size]="15" [strokeWidth]="1.75" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          class="admin-action-btn admin-action-btn-danger"
                          nz-popconfirm
                          [nzPopconfirmTitle]="'common.confirmDelete' | translate"
                          [attr.aria-label]="'common.delete' | translate"
                          (nzOnConfirm)="deactivate(c.id)"
                        >
                          <i-lucide name="trash-2" [size]="15" [strokeWidth]="1.75" aria-hidden="true" />
                        </button>
                      </div>
                    </td>
                  </tr>
                }
              </tbody>
            </nz-table>
          </div>
        </div>
      </app-async-view>

      <app-admin-drawer-shell
        [(visible)]="modalVisible"
        [title]="(editingId() ? 'admin.campaign.editTitle' : 'admin.campaign.addNew') | translate"
        [width]="540"
        [saving]="saving()"
        [dirty]="form.dirty"
        (submitted)="save()"
      >
        <form nz-form nzLayout="vertical" [formGroup]="form" class="space-y-4">
          <nz-form-item class="mb-0">
            <nz-form-label nzRequired nzFor="camp-name">{{ 'common.name' | translate }}</nz-form-label>
            <nz-form-control [nzErrorTip]="'common.required' | translate">
              <input id="camp-name" nz-input class="w-full" formControlName="name" />
            </nz-form-control>
          </nz-form-item>

          <nz-form-item class="mb-0">
            <nz-form-label nzFor="camp-desc">{{ 'common.description' | translate }}</nz-form-label>
            <nz-form-control>
              <textarea id="camp-desc" nz-input rows="3" class="w-full" formControlName="description"></textarea>
            </nz-form-control>
          </nz-form-item>

          <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <nz-form-item class="mb-0">
              <nz-form-label nzRequired>{{ 'admin.campaign.startsAt' | translate }}</nz-form-label>
              <nz-form-control [nzErrorTip]="'common.required' | translate">
                <nz-date-picker nzShowTime nzFormat="dd/MM/yyyy HH:mm" class="w-full" formControlName="startsAt" />
              </nz-form-control>
            </nz-form-item>

            <nz-form-item class="mb-0">
              <nz-form-label nzRequired>{{ 'admin.campaign.endsAt' | translate }}</nz-form-label>
              <nz-form-control [nzErrorTip]="'common.required' | translate">
                <nz-date-picker nzShowTime nzFormat="dd/MM/yyyy HH:mm" class="w-full" formControlName="endsAt" />
              </nz-form-control>
            </nz-form-item>
          </div>

          <div class="grid grid-cols-1 sm:grid-cols-2 gap-4 items-end">
            <nz-form-item class="mb-0">
              <nz-form-label nzFor="camp-limit">{{ 'admin.campaign.perUserLimit' | translate }}</nz-form-label>
              <nz-form-control>
                <nz-input-number id="camp-limit" class="w-full" [nzMin]="1" formControlName="perUserLimit" />
              </nz-form-control>
            </nz-form-item>

            <div class="flex items-center justify-between h-9">
              <span class="text-sm font-medium text-[var(--color-text-secondary)]">{{ 'admin.customers.active' | translate }}</span>
              <nz-switch formControlName="active" />
            </div>
          </div>
        </form>
      </app-admin-drawer-shell>
    </div>
  `,
})
export class AdminCampaignsComponent implements OnInit {
  readonly embedded = input(false);
  private readonly svc = inject(MerchandisingService);
  private readonly fb = inject(FormBuilder);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly campaigns = signal<CampaignDto[]>([]);
  readonly query = signal('');
  readonly modalVisible = signal(false);
  readonly editingId = signal<number | null>(null);

  readonly filteredCampaigns = computed(() => {
    const q = this.query().toLowerCase().trim();
    if (!q) return this.campaigns();
    return this.campaigns().filter((c) => c.name.toLowerCase().includes(q));
  });

  readonly form = this.fb.group({
    name: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(255)]),
    description: this.fb.nonNullable.control(''),
    startsAt: this.fb.control<Date | null>(null, Validators.required),
    endsAt: this.fb.control<Date | null>(null, Validators.required),
    perUserLimit: this.fb.nonNullable.control(1, [Validators.required, Validators.min(1)]),
    active: this.fb.nonNullable.control(true),
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set(null);
    this.svc.listCampaigns().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => { this.campaigns.set(list); this.loading.set(false); },
      error: (err) => { this.loadError.set(errorMessage(err)); this.loading.set(false); },
    });
  }

  openCreate(): void {
    this.editingId.set(null);
    const now = new Date();
    const next = new Date(now.getTime() + 7 * 86400000);
    this.form.reset({ name: '', description: '', startsAt: now, endsAt: next, perUserLimit: 1, active: true });
    this.form.markAsPristine();
    this.modalVisible.set(true);
  }

  openEdit(c: CampaignDto): void {
    this.editingId.set(c.id);
    this.form.reset({
      name: c.name,
      description: c.description ?? '',
      startsAt: new Date(c.startsAt),
      endsAt: new Date(c.endsAt),
      perUserLimit: c.perUserLimit,
      active: c.active,
    });
    this.form.markAsPristine();
    this.modalVisible.set(true);
  }

  save(): void {
    if (this.form.invalid) { markFormTouched(this.form); return; }
    const v = this.form.getRawValue();
    if (!v.startsAt || !v.endsAt) return;
    const payload = {
      name: v.name.trim(),
      description: v.description.trim() || null,
      startsAt: v.startsAt.toISOString(),
      endsAt: v.endsAt.toISOString(),
      perUserLimit: Number(v.perUserLimit) || 1,
      active: v.active,
    };
    this.saving.set(true);
    const id = this.editingId();
    (id ? this.svc.updateCampaign(id, payload) : this.svc.createCampaign(payload))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => { this.saving.set(false); this.modalVisible.set(false); this.load(); },
        error: (err) => {
          this.saving.set(false);
          this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.campaign.manage'), message: errorMessage(err) });
        },
      });
  }

  deactivate(id: number): void {
    this.svc.deleteCampaign(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.load(),
      error: (err) => this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.campaign.manage'), message: errorMessage(err) }),
    });
  }
}
