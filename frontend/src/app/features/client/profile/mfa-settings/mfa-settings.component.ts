import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MfaService, MfaSetupPayload } from '@core/auth/mfa.service';
import { ToastService } from '@core/services/toast/toast.service';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzIconModule } from 'ng-zorro-antd/icon';

@Component({
  selector: 'app-mfa-settings',
  imports: [FormsModule, NzButtonModule, NzInputModule, NzTagModule, NzAlertModule, NzIconModule, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="space-y-5 max-w-2xl">
      <div class="flex flex-wrap items-start justify-between gap-3 pb-4 border-b border-[var(--color-border)]">
        <div class="flex items-start gap-3">
          <div class="w-9 h-9 rounded-lg bg-primary/10 text-primary flex items-center justify-center shrink-0">
            <nz-icon nzType="safety-certificate" class="text-lg" aria-hidden="true" />
          </div>
          <div>
            <h2 class="text-base font-bold text-neutral-950 dark:text-white m-0">
              {{ 'mfa.title' | translate }}
            </h2>
            <p class="text-xs text-[var(--color-text-secondary)] m-0 mt-1">
              {{ 'mfa.subtitle' | translate }}
            </p>
          </div>
        </div>
        <nz-tag [nzColor]="enabled() ? 'green' : 'default'" class="m-0 rounded-full px-3 py-0.5 text-xs font-semibold">
          {{ (enabled() ? 'mfa.enabled' : 'mfa.disabled') | translate }}
        </nz-tag>
      </div>

      @if (backupCodes().length > 0) {
        <div class="space-y-3">
          <nz-alert
            class="rounded-xl"
            nzType="warning"
            nzShowIcon
            [nzMessage]="'mfa.backupWarning' | translate"
          />
          <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 font-mono text-xs">
            @for (c of backupCodes(); track c) {
              <div class="px-2.5 py-2 rounded-xl bg-[var(--color-surface-elevated)] text-center font-semibold">
                {{ c }}
              </div>
            }
          </div>
        </div>
      }

      @if (!enabled() && !setupPayload()) {
        <div class="rounded-2xl bg-[var(--color-surface-elevated)]/80 p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <p class="text-xs text-[var(--color-text-secondary)] m-0 leading-relaxed">
            {{ 'mfa.intro' | translate }}
          </p>
          <button
            nz-button
            nzType="primary"
            class="h-11 rounded-full font-semibold px-6 shrink-0"
            (click)="startSetup()"
            [nzLoading]="loading()"
          >
            {{ 'mfa.setupBtn' | translate }}
          </button>
        </div>
      }

      @if (!enabled() && setupPayload(); as setup) {
        <div class="rounded-2xl bg-[var(--color-surface-elevated)]/80 p-5 space-y-3">
          <p class="text-xs text-[var(--color-text-secondary)] m-0">
            {{ 'mfa.secretHint' | translate }}
          </p>
          <code class="block p-3 rounded-xl bg-surface-card font-mono text-xs break-all select-all">
            {{ setup.secret }}
          </code>
          <div class="flex flex-wrap gap-2.5 items-center pt-1">
            <input
              nz-input
              [(ngModel)]="code"
              maxlength="10"
              inputmode="numeric"
              autocomplete="one-time-code"
              [attr.aria-label]="'mfa.codePlaceholder' | translate"
              [placeholder]="'mfa.codePlaceholder' | translate"
              class="max-w-[180px] h-10 rounded-xl font-mono placeholder:font-sans"
            />
            <button
              nz-button
              nzType="primary"
              class="h-10 rounded-full font-semibold px-6"
              (click)="enable()"
              [disabled]="!code.trim()"
              [nzLoading]="loading()"
            >
              {{ 'mfa.enableBtn' | translate }}
            </button>
          </div>
        </div>
      }

      @if (enabled()) {
        <div class="rounded-2xl bg-[var(--color-surface-elevated)]/80 p-5 space-y-3">
          <p class="text-xs text-[var(--color-text-secondary)] m-0">
            {{ 'mfa.manageHint' | translate }}
          </p>
          <div class="flex flex-wrap gap-2.5 items-center">
            <input
              nz-input
              [(ngModel)]="code"
              maxlength="12"
              autocomplete="one-time-code"
              [attr.aria-label]="'mfa.managePlaceholder' | translate"
              [placeholder]="'mfa.managePlaceholder' | translate"
              class="max-w-[220px] h-10 rounded-xl font-mono placeholder:font-sans"
            />
            <button nz-button nzType="default" class="h-10 rounded-full font-medium px-5" (click)="regen()" [disabled]="!code.trim()" [nzLoading]="loading()">
              {{ 'mfa.regenBtn' | translate }}
            </button>
            <button nz-button nzDanger class="h-10 rounded-full font-medium px-5" (click)="disable()" [disabled]="!code.trim()" [nzLoading]="loading()">
              {{ 'mfa.disableBtn' | translate }}
            </button>
          </div>
        </div>
      }
    </div>
  `,
})
export class MfaSettingsComponent implements OnInit {
  private readonly mfaService = inject(MfaService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly loading = signal(false);
  readonly enabled = signal(false);
  readonly setupPayload = signal<MfaSetupPayload | null>(null);
  readonly backupCodes = signal<string[]>([]);
  code = '';

  ngOnInit(): void {
    this.mfaService.getStatus().subscribe({
      next: (s) => this.enabled.set(Boolean(s?.enabled)),
      error: () => undefined,
    });
  }

  startSetup(): void {
    this.loading.set(true);
    this.mfaService.setup().subscribe({
      next: (payload) => {
        this.setupPayload.set(payload);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.toast.createNotification({ type: 'error', title: '2FA', message: this.translate.instant('mfa.setupError') });
      },
    });
  }

  enable(): void {
    if (!this.code.trim()) return;
    this.loading.set(true);
    this.mfaService.enable(this.code.trim()).subscribe({
      next: (codes) => {
        this.enabled.set(true);
        this.setupPayload.set(null);
        this.backupCodes.set(codes ?? []);
        this.code = '';
        this.loading.set(false);
        this.toast.createNotification({ type: 'success', title: '2FA', message: this.translate.instant('mfa.enabledSuccess') });
      },
      error: () => {
        this.loading.set(false);
        this.toast.createNotification({ type: 'error', title: '2FA', message: this.translate.instant('mfa.invalidCode') });
      },
    });
  }

  disable(): void {
    if (!this.code.trim()) return;
    this.loading.set(true);
    this.mfaService.disable(this.code.trim()).subscribe({
      next: () => {
        this.enabled.set(false);
        this.backupCodes.set([]);
        this.code = '';
        this.loading.set(false);
        this.toast.createNotification({ type: 'success', title: '2FA', message: this.translate.instant('mfa.disabledSuccess') });
      },
      error: () => {
        this.loading.set(false);
        this.toast.createNotification({ type: 'error', title: '2FA', message: this.translate.instant('mfa.invalidCode') });
      },
    });
  }

  regen(): void {
    if (!this.code.trim()) return;
    this.loading.set(true);
    this.mfaService.regenerateBackupCodes(this.code.trim()).subscribe({
      next: (codes) => {
        this.backupCodes.set(codes ?? []);
        this.code = '';
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.toast.createNotification({ type: 'error', title: '2FA', message: this.translate.instant('mfa.invalidCode') });
      },
    });
  }
}
