import { ErrorHandler, inject, Injectable, InjectionToken } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

export const PAGE_RELOAD_FN = new InjectionToken<() => void>('PAGE_RELOAD_FN', {
  providedIn: 'root',
  factory: () => () => {
    if (typeof window !== 'undefined') {
      window.location.reload();
    }
  },
});

const CHUNK_RELOAD_KEY = 'cineplex.chunk_reload_at';
const CHUNK_RELOAD_COOLDOWN_MS = 30_000;
const DEDUP_WINDOW_MS = 3_000;

@Injectable()
export class GlobalErrorHandler implements ErrorHandler {
  private readonly reloadFn = inject(PAGE_RELOAD_FN);
  private lastMessage = '';
  private lastTimestamp = 0;

  handleError(error: unknown): void {
    // HTTP errors are handled by ErrorInterceptor / GlobalErrorService.
    if (error instanceof HttpErrorResponse) return;

    const unwrapped = this.unwrapRejection(error);
    const message = this.extractMessage(unwrapped);

    if (this.isChunkLoadError(message)) {
      this.tryReloadOnce();
      return;
    }

    const now = Date.now();
    if (message === this.lastMessage && now - this.lastTimestamp < DEDUP_WINDOW_MS) {
      return;
    }
    this.lastMessage = message;
    this.lastTimestamp = now;
  }

  private unwrapRejection(error: unknown): unknown {
    if (typeof error === 'object' && error !== null && 'rejection' in error) {
      return (error as { rejection: unknown }).rejection;
    }
    return error;
  }

  private extractMessage(error: unknown): string {
    if (error instanceof Error) return error.message;
    if (typeof error === 'string') return error;
    return String(error ?? '');
  }

  private isChunkLoadError(message: string): boolean {
    return (
      message.includes('ChunkLoadError') ||
      message.includes('Failed to fetch dynamically imported module') ||
      message.includes('Importing a module script failed')
    );
  }

  private tryReloadOnce(): void {
    try {
      const prev = Number(sessionStorage.getItem(CHUNK_RELOAD_KEY) || '0');
      const now = Date.now();
      if (now - prev < CHUNK_RELOAD_COOLDOWN_MS) {
        return;
      }
      sessionStorage.setItem(CHUNK_RELOAD_KEY, String(now));
      this.reloadFn();
    } catch {
      this.reloadFn();
    }
  }
}
