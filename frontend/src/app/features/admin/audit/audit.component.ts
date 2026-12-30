import {
  Component,
  computed,
  inject,
  input,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { LucideAngularModule } from 'lucide-angular';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { ErrorStateComponent } from '@shared/components/error-state/error-state.component';
import { TranslatePipe } from '@ngx-translate/core';
import { AuditService } from '@domain/audit/data-access/audit.service';
import { AuditLog } from '@domain/audit/models/audit.model';
import { errorMessage } from '@shared/utils/error.helper';
import { AuditDiffRow, buildAuditDiff } from './audit-diff.util';

@Component({
  selector: 'app-audit',
  imports: [
    FormsModule,
    DatePipe,
    NzTableModule,
    NzInputModule,
    NzButtonModule,
    NzSelectModule,
    NzTagModule,
    LucideAngularModule,
    AdminDrawerShellComponent,
    LoadingComponent,
    ErrorStateComponent,
    TranslatePipe,
  ],
  templateUrl: './audit.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditComponent implements OnInit {
  readonly embedded = input(false);
  private auditService = inject(AuditService);

  readonly logs = signal<AuditLog[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly cursorStack = signal<(number | null)[]>([]);
  readonly currentBeforeId = signal<number | null>(null);
  readonly nextCursor = signal<number | null>(null);
  readonly hasMore = signal(false);
  readonly pageSize = signal(20);

  readonly action = signal('');
  readonly entity = signal('');
  readonly status = signal('');
  readonly selectedLog = signal<AuditLog | null>(null);
  readonly diffRows = signal<AuditDiffRow[]>([]);
  readonly okCount = computed(() => this.logs().filter((l) => l.status === 'OK' || l.status === 'SUCCESS').length);
  readonly failedCount = computed(() => this.logs().filter((l) => l.status === 'FAILED' || l.status === 'ERROR').length);
  readonly canGoPrev = computed(() => this.cursorStack().length > 0);

  ngOnInit() {
    this.applyFilters();
  }

  applyFilters() {
    this.cursorStack.set([]);
    this.currentBeforeId.set(null);
    this.loadCursorPage(null);
  }

  load() {
    this.loadCursorPage(this.currentBeforeId());
  }

  private loadCursorPage(beforeId: number | null) {
    this.loading.set(true);
    this.error.set(null);
    this.auditService
      .searchCursor(
        {
          action: this.action().trim() || undefined,
          entity: this.entity().trim() || undefined,
          status: this.status() || undefined,
        },
        beforeId,
        this.pageSize(),
      )
      .subscribe({
        next: (page) => {
          this.logs.set(page.items ?? []);
          this.nextCursor.set(page.nextCursor ?? null);
          this.hasMore.set(Boolean(page.hasMore));
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  nextPage() {
    const next = this.nextCursor();
    if (!this.hasMore() || next == null) return;
    this.cursorStack.update((stack) => [...stack, this.currentBeforeId()]);
    this.currentBeforeId.set(next);
    this.loadCursorPage(next);
  }

  prevPage() {
    const stack = this.cursorStack();
    if (stack.length === 0) return;
    const prev = stack[stack.length - 1];
    this.cursorStack.set(stack.slice(0, -1));
    this.currentBeforeId.set(prev);
    this.loadCursorPage(prev);
  }

  onPageSizeChange(size: number) {
    this.pageSize.set(size);
    this.applyFilters();
  }

  clear() {
    this.action.set('');
    this.entity.set('');
    this.status.set('');
    this.applyFilters();
  }

  isRisky(action: string): boolean {
    return /REFUND|DELETE|UPDATE|REMOVE|GRANT/i.test(action);
  }

  statusColor(status: string): string {
    if (status === 'OK' || status === 'SUCCESS') return 'success';
    if (status === 'FAILED' || status === 'ERROR') return 'error';
    if (status === 'PENDING') return 'warning';
    return 'default';
  }

  statusLabelKey(status: string): string {
    if (status === 'OK' || status === 'SUCCESS') return 'admin.audit.statusOk';
    if (status === 'FAILED' || status === 'ERROR') return 'admin.audit.statusFailed';
    if (status === 'PENDING') return 'admin.audit.statusPending';
    return status;
  }

  openDetail(log: AuditLog) {
    this.selectedLog.set(log);
    this.diffRows.set(buildAuditDiff(log.oldValue, log.newValue, log.fromState, log.toState));
  }

  closeDetail() {
    this.selectedLog.set(null);
    this.diffRows.set([]);
  }
}
