import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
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
import { ToastService } from '@core/services/toast/toast.service';
import { CampaignDto, MerchandisingService } from '@domain/merchandising/data-access/merchandising.service';
import { errorMessage } from '@shared/utils/error.helper';
import { markFormTouched } from '@shared/utils/form-utils';

@Component({
  selector: 'app-admin-campaigns',
  imports: [
    DatePipe, ReactiveFormsModule, TranslatePipe, NzButtonModule, NzIconDirective,
    NzInputModule, NzInputNumberModule, NzModalModule, NzSwitchModule, NzTableModule,
    NzTagModule, AsyncViewComponent, PreventDoubleClickDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-dvh bg-[var(--color-bg-admin)] py-5 px-4 sm:px-6 lg:px-8 space-y-4">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3">
        <div>
          <h1 class="text-xl font-bold text-[var(--color-surface)] m-0">{{ 'admin.campaign.manage' | translate }}</h1>
          <p class="mt-0.5 mb-0 text-xs text-[var(--color-muted)]">{{ 'admin.campaign.subtitle' | translate }}</p>
        </div>
        <button nz-button nzType="primary" class="h-8 px-4 rounded-full text-xs font-semibold inline-flex items-center gap-1.5" (click)="openCreate()">
          <nz-icon nzType="plus" aria-hidden="true" /> {{ 'admin.campaign.addNew' | translate }}
        </button>
      </div>

      <div class="admin-kpi-strip">
        <div class="admin-kpi-chip">
          <span class="text-xs text-[var(--color-muted)]">{{ 'admin.kpi.total' | translate }}</span>
          <span class="text-lg font-bold tabular-nums text-[var(--color-surface)]">{{ campaigns().length }}</span>
        </div>
        <div class="admin-kpi-chip">
          <span class="text-xs text-[var(--color-muted)]">{{ 'admin.campaign.live' | translate }}</span>
          <span class="text-lg font-bold tabular-nums text-success">{{ liveCount() }}</span>
        </div>
      </div>

      <app-async-view [loading]="loading()" [error]="loadError()" [empty]="!loading() && !loadError() && campaigns().length === 0" [emptyText]="'admin.campaign.empty' | translate" (retry)="load()">
        <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] overflow-hidden px-4 pb-4 pt-3">
          <nz-table class="admin-dense-table" [nzData]="campaigns()" [nzFrontPagination]="true" [nzPageSize]="10">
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
              @for (c of campaigns(); track c.id) {
                <tr>
                  <td>
                    <div class="font-semibold text-sm text-[var(--color-surface)]">{{ c.name }}</div>
                    @if (c.description) { <div class="text-xs text-[var(--color-muted)] truncate max-w-md">{{ c.description }}</div> }
                  </td>
                  <td class="text-xs tabular-nums text-[var(--color-text-secondary)] whitespace-nowrap">
                    {{ c.startsAt | date: 'dd/MM/yyyy HH:mm' }} → {{ c.endsAt | date: 'dd/MM/yyyy HH:mm' }}
                  </td>
                  <td class="text-right tabular-nums text-sm">{{ c.perUserLimit }}</td>
                  <td>
                    <nz-tag [nzColor]="c.liveNow ? 'success' : (c.active ? 'gold' : 'default')" class="m-0 rounded-full text-xs">
                      {{ c.liveNow ? ('admin.campaign.live' | translate) : (c.active ? ('admin.campaign.scheduled' | translate) : ('admin.customers.inactive' | translate)) }}
                    </nz-tag>
                  </td>
                  <td class="text-right whitespace-nowrap">
                    <div class="inline-flex items-center gap-1">
                      <button type="button" class="admin-action-btn" [attr.aria-label]="'common.edit' | translate" (click)="openEdit(c)">
                        <nz-icon nzType="edit" aria-hidden="true" />
                      </button>
                      <button type="button" class="admin-action-btn admin-action-btn-danger" dawnPreventDoubleClick [attr.aria-label]="'common.delete' | translate" (click)="deactivate(c.id)">
                        <nz-icon nzType="delete" aria-hidden="true" />
                      </button>
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      </app-async-view>

      <nz-modal [nzVisible]="modalVisible()" [nzTitle]="(editingId() ? 'admin.campaign.editTitle' : 'admin.campaign.addNew') | translate" [nzFooter]="footer" (nzOnCancel)="modalVisible.set(false)">
        <ng-container *nzModalContent>
          <form [formGroup]="form" class="space-y-3">
            <div>
              <label for="camp-name" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'common.name' | translate }} *</label>
              <input id="camp-name" nz-input class="w-full rounded-xl" formControlName="name" />
            </div>
            <div>
              <label for="camp-desc" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'common.description' | translate }}</label>
              <textarea id="camp-desc" nz-input rows="2" class="w-full rounded-xl" formControlName="description"></textarea>
            </div>
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label for="camp-start" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'admin.campaign.startsAt' | translate }} *</label>
                <input id="camp-start" type="datetime-local" nz-input class="w-full rounded-xl" formControlName="startsAt" />
              </div>
              <div>
                <label for="camp-end" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'admin.campaign.endsAt' | translate }} *</label>
                <input id="camp-end" type="datetime-local" nz-input class="w-full rounded-xl" formControlName="endsAt" />
              </div>
            </div>
            <div class="grid grid-cols-2 gap-3 items-center">
              <div>
                <label for="camp-limit" class="block text-xs font-semibold text-[var(--color-text-secondary)] mb-1">{{ 'admin.campaign.perUserLimit' | translate }}</label>
                <nz-input-number id="camp-limit" class="w-full rounded-xl" [nzMin]="1" formControlName="perUserLimit" />
              </div>
              <div class="flex items-center justify-between pt-4">
                <span class="text-xs font-semibold text-[var(--color-text-secondary)]">{{ 'admin.customers.active' | translate }}</span>
                <nz-switch formControlName="active" />
              </div>
            </div>
          </form>
        </ng-container>
        <ng-template #footer>
          <button nz-button nzType="default" class="rounded-full" (click)="modalVisible.set(false)">{{ 'common.cancel' | translate }}</button>
          <button nz-button nzType="primary" class="rounded-full" dawnPreventDoubleClick [nzLoading]="saving()" (click)="save()">{{ 'common.save' | translate }}</button>
        </ng-template>
      </nz-modal>
    </div>
  `,
})
export class AdminCampaignsComponent implements OnInit {
  private readonly svc = inject(MerchandisingService);
  private readonly fb = inject(FormBuilder);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly campaigns = signal<CampaignDto[]>([]);
  readonly modalVisible = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly liveCount = computed(() => this.campaigns().filter((c) => c.liveNow).length);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(255)]],
    description: [''],
    startsAt: ['', Validators.required],
    endsAt: ['', Validators.required],
    perUserLimit: [1, [Validators.required, Validators.min(1)]],
    active: [true],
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
    this.form.reset({
      name: '',
      description: '',
      startsAt: now.toISOString().slice(0, 16),
      endsAt: next.toISOString().slice(0, 16),
      perUserLimit: 1,
      active: true,
    });
    this.modalVisible.set(true);
  }

  openEdit(c: CampaignDto): void {
    this.editingId.set(c.id);
    this.form.reset({
      name: c.name,
      description: c.description ?? '',
      startsAt: c.startsAt.slice(0, 16),
      endsAt: c.endsAt.slice(0, 16),
      perUserLimit: c.perUserLimit,
      active: c.active,
    });
    this.modalVisible.set(true);
  }

  save(): void {
    if (this.form.invalid) { markFormTouched(this.form); return; }
    const v = this.form.getRawValue();
    const payload = {
      name: v.name.trim(),
      description: v.description.trim() || null,
      startsAt: new Date(v.startsAt).toISOString(),
      endsAt: new Date(v.endsAt).toISOString(),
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
