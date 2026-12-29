import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';

@Component({
  selector: 'app-page-header',
  imports: [NzButtonModule, NzIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-wrap items-center justify-between gap-3 mb-6 pb-4 border-b border-[var(--color-border)]">
      <div>
        <h1 class="text-xl sm:text-2xl font-bold tracking-tight text-neutral-950 dark:text-white m-0">
          {{ title() }}
        </h1>
        @if (subtitle()) {
          <p class="text-sm text-[var(--color-text-secondary)] m-0 mt-1">{{ subtitle() }}</p>
        }
      </div>
      <div class="flex items-center gap-2">
        @if (actionLabel()) {
          <button nz-button nzType="primary" (click)="actionClick.emit()">
            @if (actionIcon()) {
              <nz-icon [nzType]="actionIcon()!" aria-hidden="true" />
            }
            {{ actionLabel() }}
          </button>
        }
        <ng-content />
      </div>
    </div>
  `,
})
export class PageHeaderComponent {
  readonly title = input.required<string>();
  readonly subtitle = input<string>();
  readonly actionLabel = input<string>();
  readonly actionIcon = input<string>();
  readonly actionClick = output<void>();
}
