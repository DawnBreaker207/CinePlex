import { catchError, finalize, forkJoin, of } from 'rxjs';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { DecimalPipe } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';
import { PageHeaderComponent } from '@shared/components/page-header/page-header.component';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzCardModule } from 'ng-zorro-antd/card';

interface AnomalyFlag {
  id: number;
  flagType: string;
  severity: string;
  targetType: string;
  targetId: string;
  score: number;
  reason: string;
  resolved: boolean;
  detectedAt: string;
}

interface DemandSegment {
  clusterId: number;
  label: string;
  size: number;
  centroid?: number[];
}

@Component({
  selector: 'app-ai-insights',
  imports: [
    DecimalPipe,
    TranslatePipe,
    PageHeaderComponent,
    AsyncViewComponent,
    NzTableModule,
    NzTagModule,
    NzCardModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="min-h-screen bg-[var(--color-bg-admin)] space-y-6 py-6 px-4 sm:px-6 lg:px-8">
      <app-page-header
        [title]="'admin.ai.title' | translate"
        [subtitle]="'admin.ai.subtitle' | translate"
        [actionLabel]="'admin.ai.refresh' | translate"
        actionIcon="reload"
        (actionClick)="reload()"
      />

      <nz-card [nzTitle]="'admin.ai.segmentsTitle' | translate" class="rounded-2xl border-[var(--color-border)] bg-surface-card">
        <app-async-view
          [loading]="loading()"
          [error]="segmentsError()"
          [empty]="segments().length === 0"
          [emptyText]="'admin.ai.segmentsEmpty' | translate"
          (retry)="reload()"
        >
          <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            @for (seg of segments(); track seg.clusterId) {
              <div class="rounded-2xl border border-[var(--color-border)] p-4 bg-[var(--color-surface-elevated)]">
                <div class="text-xs font-mono tabular-nums uppercase text-[var(--color-text-secondary)]">
                  {{ 'admin.ai.cluster' | translate }} #{{ seg.clusterId }}
                </div>
                <div class="text-base font-semibold text-[var(--color-surface)] mt-1">{{ seg.label }}</div>
                <div class="text-2xl font-bold tabular-nums text-primary mt-2">{{ seg.size }}</div>
                <div class="text-xs text-[var(--color-text-secondary)]">{{ 'admin.ai.customers' | translate }}</div>
              </div>
            }
          </div>
        </app-async-view>
      </nz-card>

      <nz-card [nzTitle]="'admin.ai.flagsTitle' | translate" class="rounded-2xl border-[var(--color-border)] bg-surface-card">
        <app-async-view
          [loading]="loading()"
          [error]="flagsError()"
          [empty]="flags().length === 0"
          [emptyText]="'admin.ai.flagsEmpty' | translate"
          (retry)="reload()"
        >
          <div class="overflow-x-auto">
            <nz-table [nzData]="flags()" nzSize="middle" [nzShowPagination]="false">
              <thead>
                <tr>
                  <th>{{ 'admin.ai.colType' | translate }}</th>
                  <th>{{ 'admin.ai.colSeverity' | translate }}</th>
                  <th>{{ 'admin.ai.colTarget' | translate }}</th>
                  <th>{{ 'admin.ai.colScore' | translate }}</th>
                  <th>{{ 'admin.ai.colReason' | translate }}</th>
                  <th>{{ 'admin.ai.colStatus' | translate }}</th>
                </tr>
              </thead>
              <tbody>
                @for (flag of flags(); track flag.id) {
                  <tr>
                    <td class="font-mono text-xs">{{ flag.flagType }}</td>
                    <td>
                      <nz-tag [nzColor]="flag.severity === 'HIGH' ? 'red' : flag.severity === 'MEDIUM' ? 'orange' : 'blue'">
                        {{ flag.severity }}
                      </nz-tag>
                    </td>
                    <td class="font-mono tabular-nums text-xs">{{ flag.targetType }} #{{ flag.targetId }}</td>
                    <td class="font-mono tabular-nums">{{ flag.score | number:'1.2-2' }}</td>
                    <td class="text-sm">{{ flag.reason }}</td>
                    <td>
                      <nz-tag [nzColor]="flag.resolved ? 'green' : 'volcano'">
                        {{ (flag.resolved ? 'admin.ai.statusResolved' : 'admin.ai.statusOpen') | translate }}
                      </nz-tag>
                    </td>
                  </tr>
                }
              </tbody>
            </nz-table>
          </div>
        </app-async-view>
      </nz-card>
    </div>
  `,
})
export class AiInsightsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly translate = inject(TranslateService);
  readonly loading = signal(false);
  readonly flagsError = signal<string | null>(null);
  readonly segmentsError = signal<string | null>(null);
  readonly flags = signal<AnomalyFlag[]>([]);
  readonly segments = signal<DemandSegment[]>([]);

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    const base = getRuntimeConfig().apiUrl;
    this.loading.set(true);
    this.flagsError.set(null);
    this.segmentsError.set(null);

    forkJoin({
      flags: this.http.get<ApiRes<AnomalyFlag[] | { content?: AnomalyFlag[] }>>(`${base}/ai/flags`).pipe(
        catchError(() => {
          this.flagsError.set(this.translate.instant('admin.ai.flagsError'));
          return of(null);
        }),
      ),
      segments: this.http.get<ApiRes<DemandSegment[] | { content?: DemandSegment[] }>>(`${base}/ai/analytics/segments`).pipe(
        catchError(() => {
          this.segmentsError.set(this.translate.instant('admin.ai.segmentsError'));
          return of(null);
        }),
      ),
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ flags, segments }) => {
        const flagData = flags?.data;
        const segData = segments?.data;
        this.flags.set(Array.isArray(flagData) ? flagData : (flagData?.content ?? []));
        this.segments.set(Array.isArray(segData) ? segData : (segData?.content ?? []));
      });
  }
}
