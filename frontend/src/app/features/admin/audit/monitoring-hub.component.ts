import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { AuditComponent } from './audit.component';
import { BatchJobsComponent } from '../jobs/batch-jobs.component';

type MonitoringTab = 'audit' | 'jobs';

@Component({
  selector: 'app-monitoring-hub',
  imports: [TranslatePipe, LucideAngularModule, AuditComponent, BatchJobsComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="admin-page space-y-5">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3 pb-3 border-b border-[var(--color-border)]">
        <div>
          <h1 class="text-lg font-semibold text-[var(--color-surface)] tracking-tight m-0">
            {{ 'sidebar.monitoring' | translate }}
          </h1>
          <p class="text-xs text-[var(--color-muted)] m-0 mt-0.5">
            {{ 'admin.audit.subtitle' | translate }}
          </p>
        </div>
      </div>

      <div role="tablist" class="admin-segmented">
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'audit'"
          [attr.data-active]="activeTab() === 'audit'"
          (click)="setTab('audit')"
        >
          <i-lucide name="scroll-text" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'sidebar.audit' | translate }}</span>
        </button>
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'jobs'"
          [attr.data-active]="activeTab() === 'jobs'"
          (click)="setTab('jobs')"
        >
          <i-lucide name="clock" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'sidebar.jobs' | translate }}</span>
        </button>
      </div>

      @if (activeTab() === 'jobs') {
        <app-batch-jobs [embedded]="true" />
      } @else {
        <app-audit [embedded]="true" />
      }
    </div>
  `,
})
export class MonitoringHubComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly activeTab = signal<MonitoringTab>('audit');

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.get('tab') === 'jobs') {
      this.activeTab.set('jobs');
    }
  }

  setTab(tab: MonitoringTab): void {
    this.activeTab.set(tab);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: tab === 'audit' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
