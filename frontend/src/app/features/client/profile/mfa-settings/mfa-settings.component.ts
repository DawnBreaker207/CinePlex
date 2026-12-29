import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MfaService, MfaSetupPayload } from '@core/auth/mfa.service';
import { ToastService } from '@core/services/ui/toast.service';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzIconModule } from 'ng-zorro-antd/icon';

@Component({
  selector: 'app-mfa-settings',
  imports: [FormsModule, NzButtonModule, NzInputModule, NzTagModule, NzAlertModule, NzIconModule, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './mfa-settings.component.html',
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
