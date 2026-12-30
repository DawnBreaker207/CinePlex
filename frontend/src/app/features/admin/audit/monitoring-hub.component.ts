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
  templateUrl: './monitoring-hub.component.html',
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
