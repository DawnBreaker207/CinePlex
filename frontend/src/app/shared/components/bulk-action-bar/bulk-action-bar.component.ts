import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NzButtonModule } from 'ng-zorro-antd/button';

@Component({
  selector: 'app-bulk-action-bar',
  imports: [NzButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (count() > 0) {
      <div class="fixed bottom-4 left-1/2 -translate-x-1/2 z-40 flex items-center gap-4 px-5 py-3 rounded-xl border border-[var(--color-border)] bg-white dark:bg-[#161a20] shadow-xl">
        <span class="text-sm font-semibold">Đã chọn {{ count() }} mục</span>
        <ng-content />
        <button nz-button nzSize="small" nzType="text" (click)="clearSelection.emit()">Bỏ chọn</button>
      </div>
    }
  `,
})
export class BulkActionBarComponent {
  readonly count = input(0);
  readonly clearSelection = output<void>();
}
