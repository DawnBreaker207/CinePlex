import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { ActiveSession, SessionService } from '@core/auth/session.service';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-sessions',
  standalone: true,
  imports: [DatePipe, TranslatePipe, NzButtonModule, NzIconModule, NzTagModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sessions.component.html',
})
export class SessionsComponent implements OnInit {
  private readonly sessionService = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly sessions = signal<ActiveSession[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly revokingId = signal<number | null>(null);

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.error.set(null);
    this.sessionService
      .list()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          this.sessions.set(rows);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(errorMessage(err));
          this.loading.set(false);
        },
      });
  }

  revoke(id: number) {
    this.revokingId.set(id);
    this.sessionService
      .revoke(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.sessions.update((list) => list.filter((s) => s.id !== id));
          this.revokingId.set(null);
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('sessions.title'),
            message: this.translate.instant('sessions.revoked'),
          });
        },
        error: (err) => {
          this.revokingId.set(null);
          this.error.set(errorMessage(err));
        },
      });
  }
}
