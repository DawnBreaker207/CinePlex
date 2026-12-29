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
  templateUrl: './campaigns.component.html',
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
