import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { ActiveSession, SessionService } from '@core/auth/session.service';
import { ToastService } from '@core/services/toast/toast.service';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-sessions',
  standalone: true,
  imports: [DatePipe, TranslatePipe, NzButtonModule, NzIconModule, NzTagModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="space-y-4 max-w-2xl pt-8 mt-8 border-t border-[var(--color-border)]">
      <div class="flex items-start justify-between gap-3">
        <div>
          <h3 class="text-base font-bold text-[var(--color-surface)] m-0">
            {{ 'sessions.title' | translate }}
          </h3>
          <p class="text-xs text-[var(--color-muted)] m-0 mt-1">
            {{ 'sessions.subtitle' | translate }}
          </p>
        </div>
        <button nz-button nzType="default" nzSize="small" class="rounded-full" (click)="load()">
          <nz-icon nzType="reload" aria-hidden="true" />
        </button>
      </div>

      @if (error(); as err) {
        <div class="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-xs text-danger">
          {{ err }}
        </div>
      }

      @if (loading()) {
        <p class="text-sm text-[var(--color-muted)] m-0">{{ 'common.loading' | translate }}</p>
      } @else if (sessions().length === 0) {
        <p class="text-sm text-[var(--color-muted)] m-0">{{ 'sessions.empty' | translate }}</p>
      } @else {
        <div class="space-y-2.5">
          @for (s of sessions(); track s.id) {
            <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3 rounded-2xl border border-[var(--color-border)] bg-[var(--color-surface-elevated)] px-4 py-3">
              <div class="min-w-0">
                <div class="flex items-center gap-2 flex-wrap">
                  <span class="text-sm font-semibold text-[var(--color-surface)] truncate max-w-xs">
                    {{ s.userAgent || ('sessions.unknownDevice' | translate) }}
                  </span>
                  @if (s.current) {
                    <nz-tag nzColor="green" class="m-0 rounded-full text-xs font-semibold">
                      {{ 'sessions.current' | translate }}
                    </nz-tag>
                  }
                </div>
                <p class="text-xs text-[var(--color-muted)] m-0 mt-1 tabular-nums">
                  @if (s.ipAddress) {
                    <span class="font-mono">{{ s.ipAddress }}</span> ·
                  }
                  {{ 'sessions.lastUsed' | translate }}:
                  {{ (s.lastUsedAt || s.createdAt) ? ((s.lastUsedAt || s.createdAt) | date: 'dd/MM/yyyy HH:mm') : '—' }}
                </p>
              </div>
              @if (!s.current) {
                <button
                  nz-button
                  nzType="default"
                  nzSize="small"
                  class="rounded-full shrink-0"
                  [disabled]="revokingId() === s.id"
                  (click)="revoke(s.id)"
                >
                  {{ 'sessions.signOut' | translate }}
                </button>
              }
            </div>
          }
        </div>
      }
    </div>
  `,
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
