import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { NzDrawerModule } from 'ng-zorro-antd/drawer';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzModalService } from 'ng-zorro-antd/modal';
import { LucideAngularModule } from 'lucide-angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { confirmDiscardChanges } from '@shared/utils/confirm-discard';

/**
 * Standard Admin Right Drawer Shell:
 * - Sticky header with title, optional subtitle, and close button
 * - Scrollable content body
 * - Sticky footer (Cancel left, Primary Save right)
 * - Auto-focus first input when opened
 * - Ctrl+Enter / Cmd+Enter quick submit
 * - Mask click disabled by default + unsaved-changes guard on dirty forms
 */
@Component({
  selector: 'app-admin-drawer-shell',
  imports: [NzDrawerModule, NzButtonModule, LucideAngularModule, TranslatePipe],
  providers: [NzModalService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(keydown)': 'onKeyDown($event)',
  },
  template: `
    <nz-drawer
      [nzVisible]="visible()"
      [nzWidth]="width()"
      [nzClosable]="false"
      [nzMaskClosable]="maskClosable()"
      [nzKeyboard]="true"
      [nzBodyStyle]="{ padding: '0', display: 'flex', flexDirection: 'column', height: '100%' }"
      (nzOnClose)="requestClose()"
    >
      <ng-container *nzDrawerContent>
        <div #container class="flex flex-col h-full bg-surface-card text-[var(--color-surface)]">
          <!-- Sticky Header -->
          <div class="shrink-0 px-5 py-3.5 border-b border-[var(--color-border)] flex items-start justify-between gap-3">
            <div class="min-w-0">
              <h2 class="text-base font-semibold text-[var(--color-surface)] m-0 truncate">
                {{ title() }}
              </h2>
              @if (subtitle()) {
                <p class="text-xs text-[var(--color-muted)] m-0 mt-0.5 truncate">
                  {{ subtitle() }}
                </p>
              }
            </div>
            <button
              type="button"
              class="admin-action-btn shrink-0"
              [attr.aria-label]="'common.cancel' | translate"
              (click)="requestClose()"
            >
              <i-lucide name="x" [size]="16" [strokeWidth]="1.75" aria-hidden="true" />
            </button>
          </div>

          <!-- Scrollable Body -->
          <div class="flex-1 min-h-0 overflow-y-auto px-5 py-4">
            <ng-content />
          </div>

          <!-- Sticky Footer -->
          @if (showFooter() && !readOnly()) {
            <div class="shrink-0 px-5 py-3 border-t border-[var(--color-border)] bg-surface-card flex items-center justify-between gap-3">
              <button
                type="button"
                nz-button
                nzType="default"
                class="h-8 px-3.5 text-xs font-medium"
                (click)="requestClose()"
              >
                {{ cancelLabel() || ('common.cancel' | translate) }}
              </button>
              <div class="flex items-center gap-2">
                <span class="hidden sm:inline text-xs text-[var(--color-muted)] font-mono">Ctrl+Enter</span>
                <button
                  type="button"
                  nz-button
                  nzType="primary"
                  class="h-8 px-4 text-xs font-semibold inline-flex items-center gap-1.5"
                  [nzLoading]="saving()"
                  [disabled]="saving() || saveDisabled()"
                  (click)="submitted.emit()"
                >
                  <i-lucide name="save" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
                  <span>{{ saveLabel() || ('common.save' | translate) }}</span>
                </button>
              </div>
            </div>
          }
        </div>
      </ng-container>
    </nz-drawer>
  `,
})
export class AdminDrawerShellComponent {
  private readonly modalService = inject(NzModalService);
  private readonly translate = inject(TranslateService);
  private readonly container = viewChild<ElementRef<HTMLElement>>('container');

  readonly visible = input<boolean>(false);
  readonly title = input.required<string>();
  readonly subtitle = input<string>('');
  readonly width = input<number | string>(600);
  readonly saving = input<boolean>(false);
  readonly readOnly = input<boolean>(false);
  readonly dirty = input<boolean>(false);
  readonly saveDisabled = input<boolean>(false);
  readonly maskClosable = input<boolean>(false);
  readonly showFooter = input<boolean>(true);
  readonly saveLabel = input<string>('');
  readonly cancelLabel = input<string>('');

  readonly visibleChange = output<boolean>();
  readonly closed = output<void>();
  readonly submitted = output<void>();

  constructor() {
    effect(() => {
      if (this.visible() && !this.readOnly()) {
        setTimeout(() => this.focusFirstControl(), 80);
      }
    });
  }

  private focusFirstControl(): void {
    const el = this.container()?.nativeElement;
    if (!el) return;
    const first = el.querySelector<HTMLElement>(
      'input:not([disabled]):not([readonly]):not([type="hidden"]), textarea:not([disabled]):not([readonly])',
    );
    first?.focus();
  }

  onKeyDown(event: KeyboardEvent): void {
    if (!this.visible() || this.readOnly() || !this.showFooter()) return;
    if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
      if (!this.saving() && !this.saveDisabled()) {
        event.preventDefault();
        this.submitted.emit();
      }
    }
  }

  requestClose(): void {
    if (this.dirty() && !this.readOnly()) {
      confirmDiscardChanges(this.modalService, this.translate, () => this.forceClose());
      return;
    }
    this.forceClose();
  }

  private forceClose(): void {
    this.visibleChange.emit(false);
    this.closed.emit();
  }
}
