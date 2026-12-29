import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { NzModalModule } from 'ng-zorro-antd/modal';

export interface CommandItem {
  label: string;
  route: string;
  icon?: string;
  group?: string;
}

@Component({
  selector: 'app-command-palette',
  imports: [FormsModule, TranslatePipe, LucideAngularModule, NzModalModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nz-modal
      [nzVisible]="visible()"
      (nzOnCancel)="closed.emit()"
      [nzFooter]="null"
      [nzClosable]="false"
      nzWidth="520px"
    >
      <ng-container *nzModalContent>
        <div class="flex items-center gap-2.5 px-3 h-10 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-elevated)] mb-3 focus-within:border-primary">
          <i-lucide name="search" [size]="16" [strokeWidth]="1.75" class="text-[var(--color-muted)] shrink-0" aria-hidden="true" />
          <input
            type="text"
            [ngModel]="query()"
            (ngModelChange)="onQueryChange($event)"
            (keydown)="onKeydown($event)"
            [placeholder]="'admin.command.placeholder' | translate"
            [attr.aria-label]="'admin.command.placeholder' | translate"
            class="w-full bg-transparent border-0 text-sm text-[var(--color-surface)] placeholder-[var(--color-muted)] focus:outline-none"
          />
          <kbd class="text-xs px-1.5 py-0.5 rounded border border-[var(--color-border)] text-[var(--color-muted)] font-mono shrink-0">ESC</kbd>
        </div>

        <div class="max-h-80 overflow-y-auto space-y-0.5" role="listbox">
          @for (item of filtered(); track item.route; let i = $index) {
            <button
              type="button"
              role="option"
              [attr.aria-selected]="activeIndex() === i"
              (click)="select(item)"
              (mouseenter)="activeIndex.set(i)"
              class="w-full flex items-center justify-between gap-3 px-3 py-2 rounded-lg text-left text-sm transition-colors border-0 cursor-pointer"
              [class]="activeIndex() === i
                ? 'bg-primary/10 text-primary font-medium'
                : 'bg-transparent text-[var(--color-surface)] hover:bg-[var(--color-surface-elevated)]'"
            >
              <span class="flex items-center gap-2.5 min-w-0">
                @if (item.icon) {
                  <i-lucide [name]="item.icon" [size]="16" [strokeWidth]="1.75" class="shrink-0" aria-hidden="true" />
                }
                <span class="truncate">{{ item.label }}</span>
              </span>
              @if (item.group) {
                <span class="text-xs text-[var(--color-muted)] shrink-0">{{ item.group }}</span>
              }
            </button>
          } @empty {
            <div class="py-8 text-center text-sm text-[var(--color-muted)]">
              {{ 'admin.command.empty' | translate }}
            </div>
          }
        </div>
      </ng-container>
    </nz-modal>
  `,
})
export class CommandPaletteComponent {
  private readonly router = inject(Router);
  readonly visible = input(false);
  readonly items = input<CommandItem[]>([]);
  readonly closed = output<void>();
  readonly query = signal('');
  readonly activeIndex = signal(0);

  readonly filtered = computed<CommandItem[]>(() => {
    const q = normalize(this.query().trim());
    if (!q) return this.items();
    return this.items().filter(
      (i) => normalize(i.label).includes(q) || i.route.toLowerCase().includes(q),
    );
  });

  constructor() {
    effect(() => {
      if (!this.visible()) {
        this.query.set('');
        this.activeIndex.set(0);
      }
    });
  }

  onQueryChange(val: string): void {
    this.query.set(val);
    this.activeIndex.set(0);
  }

  onKeydown(event: KeyboardEvent): void {
    const list = this.filtered();
    if (!list.length) return;
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      this.activeIndex.set((this.activeIndex() + 1) % list.length);
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      this.activeIndex.set((this.activeIndex() - 1 + list.length) % list.length);
    } else if (event.key === 'Enter') {
      event.preventDefault();
      this.select(list[this.activeIndex()]);
    }
  }

  select(item: CommandItem): void {
    this.closed.emit();
    void this.router.navigateByUrl(item.route);
  }
}

const normalize = (s: string): string =>
  s
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '');
