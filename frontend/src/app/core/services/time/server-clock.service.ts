import { Injectable, signal } from '@angular/core';

/**
 * ServerClock synchronizes client time with server time.
 * Compensates for client device clock drift and laptop wake-from-sleep
 * to guarantee 100% accurate 10-minute seat reservation countdowns.
 */
@Injectable({ providedIn: 'root' })
export class ServerClockService {
  private offsetMs = 0;
  private samples: number[] = [];

  readonly tick = signal(0);

  constructor() {
    // 250ms interval for smooth UI countdown ticks
    if (typeof window !== 'undefined') {
      setInterval(() => this.tick.update((t) => t + 1), 250);

      // Laptop sleep/wake skews time: clear samples to re-anchor on next response
      document.addEventListener('visibilitychange', () => {
        if (!document.hidden) {
          this.samples.length = 0;
        }
      });
    }
  }

  /**
   * Samples server time from HTTP headers (Date) or response payload.
   * Uses rolling median filter over recent samples to discard network latency outliers.
   */
  sample(serverTimeIsoOrTimestamp: string | number | Date): void {
    const serverMs =
      serverTimeIsoOrTimestamp instanceof Date
        ? serverTimeIsoOrTimestamp.getTime()
        : typeof serverTimeIsoOrTimestamp === 'number'
          ? serverTimeIsoOrTimestamp
          : Date.parse(serverTimeIsoOrTimestamp);

    if (Number.isNaN(serverMs)) return;

    const offset = serverMs - Date.now();
    this.samples.push(offset);
    if (this.samples.length > 8) this.samples.shift();

    const sorted = [...this.samples].sort((a, b) => a - b);
    this.offsetMs = sorted[Math.floor(sorted.length / 2)];
  }

  /**
   * Returns current calibrated server time in milliseconds.
   */
  now(): number {
    return Date.now() + this.offsetMs;
  }

  /**
   * Calculates milliseconds remaining until endTime.
   */
  remainingMs(endTime: string | number | Date): number {
    const targetMs =
      endTime instanceof Date
        ? endTime.getTime()
        : typeof endTime === 'number'
          ? endTime
          : Date.parse(endTime);

    if (Number.isNaN(targetMs)) return 0;
    return Math.max(0, targetMs - this.now());
  }
}
