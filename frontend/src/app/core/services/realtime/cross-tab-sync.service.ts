import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { Subject } from 'rxjs';

export interface CrossTabMessage {
  type: 'AUTH_LOGIN' | 'AUTH_LOGOUT' | 'THEME_CHANGED' | 'RESERVATION_CANCELLED' | 'SEAT_LOCKED';
  payload?: Record<string, unknown>;
}

/**
 * Synchronizes client state across multiple browser tabs using BroadcastChannel API.
 * Keeps auth, seat reservation status, and theme preferences consistent without polling.
 */
@Injectable({ providedIn: 'root' })
export class CrossTabSyncService {
  private readonly platformId = inject(PLATFORM_ID);
  private channel: BroadcastChannel | null = null;
  private readonly messages$ = new Subject<CrossTabMessage>();

  readonly messages = this.messages$.asObservable();

  constructor() {
    if (isPlatformBrowser(this.platformId) && typeof BroadcastChannel !== 'undefined') {
      try {
        this.channel = new BroadcastChannel('cineplex_cross_tab_sync');
        this.channel.onmessage = (event: MessageEvent<CrossTabMessage>) => {
          if (event?.data?.type) {
            this.messages$.next(event.data);
          }
        };
      } catch {
        // BroadcastChannel unavailable in restricted sandboxes
      }
    }
  }

  /**
   * Broadcasts an event to all other open tabs of CinePlex.
   */
  broadcast(msg: CrossTabMessage): void {
    if (this.channel) {
      try {
        this.channel.postMessage(msg);
      } catch {
        // Silent fail
      }
    }
  }

  destroy(): void {
    if (this.channel) {
      this.channel.close();
      this.channel = null;
    }
  }
}
