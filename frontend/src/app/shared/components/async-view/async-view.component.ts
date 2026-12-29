import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzAlertModule } from 'ng-zorro-antd/alert';

@Component({
  selector: 'app-async-view',
  imports: [NzSpinModule, NzEmptyModule, NzButtonModule, NzAlertModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loading()) {
      <div class="flex items-center justify-center py-12"><nz-spin nzSimple /></div>
    } @else if (error()) {
      <nz-alert nzType="error" nzShowIcon [nzMessage]="error()!" class="mb-4" />
      <button nz-button nzType="default" (click)="retry.emit()">Thử lại</button>
    } @else if (empty()) {
      <nz-empty [nzNotFoundContent]="emptyText()" class="py-8" />
    } @else {
      <ng-content />
    }
  `,
})
export class AsyncViewComponent {
  readonly loading = input(false);
  readonly error = input<string | null>(null);
  readonly empty = input(false);
  readonly emptyText = input('Không có dữ liệu.');
  readonly retry = output<void>();
}
