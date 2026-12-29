import { catchError, forkJoin, of } from 'rxjs';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { DecimalPipe } from '@angular/common';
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
    PageHeaderComponent,
    AsyncViewComponent,
    NzTableModule,
    NzTagModule,
    NzCardModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="space-y-6 p-4 md:p-6">
      <app-page-header
        title="AI Anomaly & Demand Segments"
        subtitle="Classical ML diagnostics for scalper/voucher-abuse detection and K-Means++ customer segmentation."
        actionLabel="Refresh"
        actionIcon="reload"
        (actionClick)="reload()"
      />

      <nz-card nzTitle="Customer Demand Segments">
        <app-async-view
          [loading]="loading()"
          [error]="segmentsError()"
          [empty]="segments().length === 0"
          emptyText="No segment snapshot available yet."
          (retry)="reload()"
        >
          <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            @for (seg of segments(); track seg.clusterId) {
              <div class="rounded-xl border border-[var(--color-border)] p-4 bg-[var(--color-surface-elevated)]">
                <div class="text-xs font-mono uppercase text-[var(--color-text-secondary)]">
                  Cluster #{{ seg.clusterId }}
                </div>
                <div class="text-base font-semibold mt-1">{{ seg.label }}</div>
                <div class="text-2xl font-bold text-primary mt-2">{{ seg.size }}</div>
                <div class="text-xs text-[var(--color-text-secondary)]">customers</div>
              </div>
            }
          </div>
        </app-async-view>
      </nz-card>

      <nz-card nzTitle="Anomaly Flags (Scalper / Voucher Abuse)">
        <app-async-view
          [loading]="loading()"
          [error]="flagsError()"
          [empty]="flags().length === 0"
          emptyText="No anomaly flags detected."
          (retry)="reload()"
        >
          <div class="overflow-x-auto">
          <nz-table [nzData]="flags()" nzSize="middle" [nzShowPagination]="false">
            <thead>
              <tr>
                <th>Type</th>
                <th>Severity</th>
                <th>Target</th>
                <th>Score</th>
                <th>Reason</th>
                <th>Status</th>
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
                  <td class="font-mono text-xs">{{ flag.targetType }} #{{ flag.targetId }}</td>
                  <td class="font-mono">{{ flag.score | number:'1.2-2' }}</td>
                  <td class="text-sm">{{ flag.reason }}</td>
                  <td>
                    <nz-tag [nzColor]="flag.resolved ? 'green' : 'volcano'">
                      {{ flag.resolved ? 'RESOLVED' : 'OPEN' }}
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
      flags: this.http.get<ApiRes<AnomalyFlag[]>>(`${base}/ai/flags`).pipe(
        catchError(() => {
          this.flagsError.set('Unable to load anomaly flags.');
          return of(null);
        }),
      ),
      segments: this.http.get<ApiRes<DemandSegment[]>>(`${base}/ai/analytics/segments`).pipe(
        catchError(() => {
          this.segmentsError.set('Unable to load demand segments.');
          return of(null);
        }),
      ),
    }).subscribe(({ flags, segments }) => {
      this.flags.set(flags?.data ?? []);
      this.segments.set(segments?.data ?? []);
      this.loading.set(false);
    });
  }
}
