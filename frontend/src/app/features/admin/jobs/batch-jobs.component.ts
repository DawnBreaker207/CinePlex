import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzModalService } from 'ng-zorro-antd/modal';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { map } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';
import { ToastService } from '@core/services/toast/toast.service';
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
  imports: [DatePipe, TranslatePipe, NzButtonModule, NzIconModule, NzTableModule, NzTagModule],
  providers: [NzModalService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-dvh bg-[var(--color-bg-admin)] py-6 px-4 sm:px-6 lg:px-8">
      <div class="mb-6 flex items-start justify-between gap-4 flex-wrap">
        <div>
          <h1 class="text-2xl font-bold text-[var(--color-surface)] m-0">
            {{ 'admin.jobs.title' | translate }}
          </h1>
          <p class="text-sm text-[var(--color-text-secondary)] mt-1 mb-0">
            {{ 'admin.jobs.subtitle' | translate }}
          </p>
        </div>
        <button nz-button nzType="default" class="rounded-full" (click)="load()">
          <nz-icon nzType="reload" aria-hidden="true" />
          {{ 'admin.dashboard.refresh' | translate }}
        </button>
      </div>

      @if (error(); as err) {
        <div class="mb-4 rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
          {{ err }}
        </div>
      }

      <div class="rounded-2xl border border-[var(--color-border)] bg-surface-card p-5 overflow-x-auto">
        <nz-table [nzData]="jobs()" [nzLoading]="loading()" nzTemplateMode [nzFrontPagination]="false">
          <thead>
            <tr>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'admin.jobs.name' | translate }}</th>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'admin.jobs.schedule' | translate }}</th>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'common.status' | translate }}</th>
              <th class="font-semibold text-[var(--color-muted)]">{{ 'admin.jobs.lastRun' | translate }}</th>
              <th class="font-semibold text-right text-[var(--color-muted)]">{{ 'common.action' | translate }}</th>
            </tr>
          </thead>
          <tbody>
            @for (job of jobs(); track job.name) {
              <tr>
                <td class="font-mono text-xs font-semibold text-[var(--color-surface)]">{{ job.name }}</td>
                <td class="font-mono text-xs text-[var(--color-text-secondary)]">{{ job.schedule }}</td>
                <td>
                  <nz-tag [nzColor]="statusColor(job.status)" class="m-0 rounded-full font-semibold">
                    {{ job.status }}
                  </nz-tag>
                </td>
                <td class="tabular-nums text-xs text-[var(--color-text-secondary)]">
                  {{ job.lastRunAt ? (job.lastRunAt | date: 'dd/MM/yyyy HH:mm:ss') : '—' }}
                </td>
                <td class="text-right">
                  <button
                    nz-button
                    nzType="default"
                    nzSize="small"
                    class="rounded-full"
                    [disabled]="job.status === 'RUNNING'"
                    (click)="confirmRun(job)"
                  >
                    <nz-icon nzType="play-circle" nzTheme="fill" aria-hidden="true" />
                    {{ 'admin.jobs.runNow' | translate }}
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </nz-table>
      </div>
    </div>
  `,
})
export class BatchJobsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly modal = inject(NzModalService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly baseUrl = `${environment.apiUrl}/admin/jobs`;

  readonly jobs = signal<BatchJobStatus[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.error.set(null);
    this.http
      .get<ApiRes<BatchJobStatus[]>>(this.baseUrl)
      .pipe(
        map((res) => res.data ?? []),
        takeUntilDestroyed(this.destroyRef),
      )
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
    this.http
      .post<ApiRes<BatchJobStatus>>(`${this.baseUrl}/${name}/run`, {})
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
