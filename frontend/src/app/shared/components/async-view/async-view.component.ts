import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { NzSpinModule } from 'ng-zorro-antd/spin';

@Component({
  selector: 'app-async-view',
  imports: [TranslatePipe, LucideAngularModule, NzSpinModule, NzEmptyModule, NzButtonModule, NzAlertModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loading()) {
      <div class="flex items-center justify-center py-12"><nz-spin nzSimple /></div>
    } @else if (error()) {
      <div class="rounded-xl border border-[var(--color-border)] bg-surface-card p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <nz-alert nzType="error" nzShowIcon [nzMessage]="error()!" class="flex-1 border-0 bg-transparent p-0" />
        <button nz-button nzType="default" class="shrink-0 inline-flex items-center gap-1.5" (click)="retry.emit()">
          <i-lucide name="refresh-cw" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'common.retry' | translate }}</span>
        </button>
      </div>
    } @else if (empty()) {
      <nz-empty [nzNotFoundContent]="emptyText() || ('common.noData' | translate)" class="py-8" />
    } @else {
      <ng-content />
    }
  `,
})
export class AsyncViewComponent {
  readonly loading = input(false);
  readonly error = input<string | null>(null);
  readonly empty = input(false);
  readonly emptyText = input<string>('');
  readonly retry = output<void>();
}
