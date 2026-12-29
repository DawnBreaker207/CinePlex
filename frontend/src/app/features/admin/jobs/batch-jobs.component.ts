import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { BatchJobsApiService } from '@domain/jobs/data-access/batch-jobs.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzModalService } from 'ng-zorro-antd/modal';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { LucideAngularModule } from 'lucide-angular';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';

export interface BatchJobStatus {
  name: string;
  schedule: string;
  status: string;
  lastRunAt: string | null;
  lastError: string | null;
}

@Component({
  selector: 'app-batch-jobs',
  standalone: true,
  imports: [DatePipe, TranslatePipe, NzButtonModule, LucideAngularModule, NzTableModule, NzTagModule],
  providers: [NzModalService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div [class]="embedded() ? 'space-y-4' : 'admin-page space-y-5'">
      <div class="flex items-start justify-between gap-4 flex-wrap">
        @if (!embedded()) {
          <div>
            <h1 class="m-0">{{ 'admin.jobs.title' | translate }}</h1>
            <p class="text-sm text-[var(--color-muted)] mt-1 mb-0">
              {{ 'admin.jobs.subtitle' | translate }}
            </p>
          </div>
        } @else {
          <p class="text-sm text-[var(--color-muted)] m-0">{{ 'admin.jobs.subtitle' | translate }}</p>
        }
        <button nz-button nzType="default" class="inline-flex items-center gap-1.5" (click)="load()">
          <i-lucide name="refresh-cw" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'admin.dashboard.refresh' | translate }}</span>
        </button>
      </div>

      @if (error(); as err) {
        <div class="rounded-[6px] border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
          {{ err }}
        </div>
      }

      <div class="admin-surface overflow-hidden">
        <div class="overflow-x-auto">
          <nz-table class="admin-dense-table" [nzData]="jobs()" [nzLoading]="loading()" nzTemplateMode [nzFrontPagination]="false">
            <thead>
              <tr>
                <th>{{ 'admin.jobs.name' | translate }}</th>
                <th>{{ 'admin.jobs.schedule' | translate }}</th>
                <th>{{ 'common.status' | translate }}</th>
                <th>{{ 'admin.jobs.lastRun' | translate }}</th>
                <th class="text-right">{{ 'common.action' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (job of jobs(); track job.name) {
                <tr>
                  <td class="font-mono text-sm font-medium text-[var(--color-surface)]">{{ job.name }}</td>
                  <td class="font-mono text-xs text-[var(--color-text-secondary)]">{{ job.schedule }}</td>
                  <td>
                    <nz-tag [nzColor]="statusColor(job.status)" class="m-0">
                      {{ job.status }}
                    </nz-tag>
                  </td>
                  <td class="tabular-nums text-[var(--color-text-secondary)]">
                    {{ job.lastRunAt ? (job.lastRunAt | date: 'dd/MM/yyyy HH:mm:ss') : '—' }}
                  </td>
                  <td class="text-right">
                    <button
                      nz-button
                      nzType="default"
                      nzSize="small"
                      class="inline-flex items-center gap-1.5"
                      [disabled]="job.status === 'RUNNING'"
                      (click)="confirmRun(job)"
                    >
                      <i-lucide name="play" [size]="12" [strokeWidth]="1.75" aria-hidden="true" />
                      <span>{{ 'admin.jobs.runNow' | translate }}</span>
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      </div>
    </div>
  `,
})
export class BatchJobsComponent implements OnInit {
  readonly embedded = input(false);
  private readonly jobsApi = inject(BatchJobsApiService);
  private readonly modal = inject(NzModalService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly jobs = signal<BatchJobStatus[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.error.set(null);
    this.jobsApi
      .list<BatchJobStatus>()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          this.jobs.set(rows);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  confirmRun(job: BatchJobStatus) {
    this.modal.confirm({
      nzTitle: this.translate.instant('admin.jobs.confirmTitle'),
      nzContent: job.name,
      nzOkText: this.translate.instant('admin.jobs.runNow'),
      nzCancelText: this.translate.instant('common.cancel'),
      nzOnOk: () => this.runJob(job.name),
    });
  }

  private runJob(name: string) {
    this.jobsApi
      .run<BatchJobStatus>(name)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('admin.jobs.title'),
            message: this.translate.instant('admin.jobs.triggered'),
          });
          this.load();
        },
        error: (err) => this.error.set(errorMessage(err)),
      });
  }

  statusColor(status: string): string {
    if (status === 'SUCCESS') return 'success';
    if (status === 'RUNNING') return 'processing';
    if (status === 'FAILED') return 'error';
    return 'default';
  }
}
