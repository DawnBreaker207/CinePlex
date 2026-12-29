import { isPlatformBrowser } from '@angular/common';
import { inject, Injectable, PLATFORM_ID } from '@angular/core';

interface WakeLockSentinelLike {
  release(): Promise<void>;
}

/**
 * Keeps the screen awake during QR check-in scanning or ticket QR display at the gate.
 */
@Injectable({ providedIn: 'root' })
export class WakeLockService {
  private readonly platformId = inject(PLATFORM_ID);
  private sentinel: WakeLockSentinelLike | null = null;

  async acquire(): Promise<void> {
    if (!isPlatformBrowser(this.platformId)) return;
    const nav = navigator as Navigator & { wakeLock?: { request(type: 'screen'): Promise<WakeLockSentinelLike> } };
    if (!nav.wakeLock || this.sentinel) return;
    try {
      this.sentinel = await nav.wakeLock.request('screen');
    } catch {
      this.sentinel = null;
    }
  }

  async release(): Promise<void> {
    if (!this.sentinel) return;
    try {
      await this.sentinel.release();
    } catch {
      // Ignore release errors when tab is already hidden.
    } finally {
      this.sentinel = null;
    }
  }
}
