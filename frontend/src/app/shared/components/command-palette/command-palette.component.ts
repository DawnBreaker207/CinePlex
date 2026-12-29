import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzIconModule } from 'ng-zorro-antd/icon';

export interface CommandItem {
  label: string;
  route: string;
  icon?: string;
}

@Component({
  selector: 'app-command-palette',
  imports: [FormsModule, NzModalModule, NzInputModule, NzIconModule],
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
        <input
          nz-input
          nzSize="large"
          [(ngModel)]="query"
          placeholder="Tìm nhanh trang (dashboard, pos, movie, audit...)"
          aria-label="Tìm nhanh trang"
          class="mb-3 rounded-xl"
        />
        <div class="max-h-72 overflow-y-auto space-y-1">
          @for (item of filtered(); track item.route) {
            <button
              type="button"
              (click)="select(item)"
              class="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-left text-sm hover:bg-primary/10 hover:text-primary transition-colors bg-transparent border-0 cursor-pointer"
            >
              @if (item.icon) {
                <nz-icon [nzType]="item.icon" aria-hidden="true" />
              }
              <span>{{ item.label }}</span>
            </button>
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
  query = signal('');

  filtered(): CommandItem[] {
    const q = this.query().trim().toLowerCase();
    return q
      ? this.items().filter((i) => i.label.toLowerCase().includes(q) || i.route.toLowerCase().includes(q))
      : this.items();
  }

  select(item: CommandItem): void {
    this.closed.emit();
    void this.router.navigateByUrl(item.route);
  }
}
