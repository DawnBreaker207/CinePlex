import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { LucideAngularModule } from 'lucide-angular';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';

@Component({
  selector: 'app-page-header',
  imports: [LucideAngularModule, NzButtonModule, NzIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-5 pb-4 border-b border-[var(--color-border)]">
      <div class="min-w-0">
        <div class="flex items-baseline gap-2.5 flex-wrap">
          <h1 class="text-xl font-semibold tracking-tight text-[var(--color-surface)] m-0">
            {{ title() }}
          </h1>
          @if (count() !== null && count() !== undefined) {
            <span class="text-xs font-medium text-[var(--color-muted)] tabular-nums">
              {{ count() }}
            </span>
          }
        </div>
        @if (subtitle()) {
          <p class="text-xs text-[var(--color-muted)] m-0 mt-1">{{ subtitle() }}</p>
        }
      </div>
      <div class="flex items-center gap-2 shrink-0 flex-wrap">
        @if (actionLabel()) {
          <button nz-button nzType="primary" class="h-8 px-3.5 text-xs font-semibold inline-flex items-center gap-1.5" (click)="actionClick.emit()">
            @if (actionLucideIcon()) {
              <i-lucide [name]="actionLucideIcon()!" [size]="15" [strokeWidth]="1.75" aria-hidden="true" />
            } @else if (actionIcon()) {
              <nz-icon [nzType]="actionIcon()!" aria-hidden="true" />
            }
            <span>{{ actionLabel() }}</span>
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
  readonly count = input<number | string | null>(null);
  readonly actionLabel = input<string>();
  readonly actionIcon = input<string>();
  readonly actionLucideIcon = input<string>();
  readonly actionClick = output<void>();
}
