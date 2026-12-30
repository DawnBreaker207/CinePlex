import { inject, Injectable, Injector } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { NzNotificationService } from 'ng-zorro-antd/notification';

export type NotificationInfo = {
  type: 'success' | 'info' | 'warning' | 'error';
  title: string;
  message: string;
  duration: number;
  requestId: string;
  position:
    | 'top'
    | 'bottom'
    | 'topLeft'
    | 'topRight'
    | 'bottomLeft'
    | 'bottomRight';
};

const MAX_STACK = 4;
const DEDUP_WINDOW_MS = 2_500;

@Injectable({
  providedIn: 'root',
})
export class ToastService {
  private notification = inject(NzNotificationService);
  private injector = inject(Injector);
  private recent = new Map<string, number>();

  createNotification(info: Partial<NotificationInfo> = {}) {
    // NOTE: TranslateService is resolved lazily (not in the constructor).
    // Eager injection creates a DI cycle that breaks ALL http requests:
    // HttpClient → ErrorInterceptor → GlobalErrorService → ToastService
    // → TranslateService → TranslateLoader → HttpClient (NG0200).
    const type = info.type ?? 'info';
    const title: string =
      info.title ?? this.injector.get(TranslateService).instant('error.title');
    const baseMessage: string =
      info.message ?? this.injector.get(TranslateService).instant('error.unknown');
    const message = info.requestId
      ? `${baseMessage} (Mã: ${info.requestId})`
      : baseMessage;

    const dedupKey = `${type}|${title}|${message}`;
    const now = Date.now();
    const prev = this.recent.get(dedupKey);
    if (prev !== undefined && now - prev < DEDUP_WINDOW_MS) {
      return;
    }
    this.recent.set(dedupKey, now);
    this.pruneRecent(now);

    const defaultPos =
      typeof window !== 'undefined' && window.location.pathname.startsWith('/admin')
        ? 'bottomRight'
        : 'topRight';

    const ref = this.notification.create(type, title, message, {
      nzPlacement: info.position ?? defaultPos,
      nzDuration: info.duration ?? 3000,
      nzPauseOnHover: true,
    });
    // Allow same toast again once dismissed by user or timeout.
    ref.onClose?.subscribe(() => {
      if (this.recent.get(dedupKey) === now) {
        this.recent.delete(dedupKey);
      }
    });
  }

  private pruneRecent(now: number): void {
    for (const [k, ts] of this.recent.entries()) {
      if (now - ts >= DEDUP_WINDOW_MS) {
        this.recent.delete(k);
      }
    }
    while (this.recent.size > MAX_STACK * 2) {
      const oldest = this.recent.keys().next().value;
      if (oldest === undefined) break;
      this.recent.delete(oldest);
    }
  }
}
