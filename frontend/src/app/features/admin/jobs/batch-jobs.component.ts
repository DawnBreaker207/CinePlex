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
  templateUrl: './batch-jobs.component.html',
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
