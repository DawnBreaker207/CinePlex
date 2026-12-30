import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';

/**
 * Manages background tab notifications using the Page Visibility API and Title Flashing.
 * Alerts moviegoers when their 10-minute seat reservation is about to expire while browsing other tabs.
 */
@Injectable({ providedIn: 'root' })
export class TabAlertService {
  private readonly platformId = inject(PLATFORM_ID);

  readonly isTabHidden = signal(false);

  private originalTitle = '';
  private flashTimer: ReturnType<typeof setInterval> | null = null;
  private isAlerting = false;

  constructor() {
    if (isPlatformBrowser(this.platformId) && typeof document !== 'undefined') {
      this.isTabHidden.set(document.hidden);
      document.addEventListener('visibilitychange', () => {
        const hidden = document.hidden;
        this.isTabHidden.set(hidden);
        if (!hidden && this.isAlerting) {
          this.stopAlert();
        }
      });
    }
  }

  /**
   * Triggers title flashing if the tab is hidden.
   * Alternates between the urgent alert message and the original document title.
   */
  alert(message: string): void {
    if (!isPlatformBrowser(this.platformId) || typeof document === 'undefined') return;
    if (!document.hidden) return;

    if (!this.isAlerting) {
      this.originalTitle = document.title;
      this.isAlerting = true;
    }

    if (this.flashTimer) clearInterval(this.flashTimer);

    let toggle = false;
    this.flashTimer = setInterval(() => {
      document.title = toggle ? message : this.originalTitle;
      toggle = !toggle;
    }, 850);
  }

  /**
   * Stops title flashing and restores the canonical document title.
   */
  stopAlert(): void {
    if (this.flashTimer) {
      clearInterval(this.flashTimer);
      this.flashTimer = null;
    }
    if (this.isAlerting && this.originalTitle) {
      document.title = this.originalTitle;
      this.isAlerting = false;
    }
  }
}
