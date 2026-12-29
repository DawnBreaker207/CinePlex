import { Injectable, OnDestroy, signal } from '@angular/core';

/**
 * ServerClock synchronizes client time with server time.
 * Compensates for client device clock drift and laptop wake-from-sleep
 * to guarantee accurate seat reservation countdowns.
 */
@Injectable({ providedIn: 'root' })
export class ServerClockService implements OnDestroy {
  private offsetMs = 0;
  private samples: number[] = [];
  private intervalId?: ReturnType<typeof setInterval>;
  private readonly visibilityHandler = () => {
    if (typeof document !== 'undefined' && !document.hidden) {
      this.samples.length = 0;
    }
  };

  readonly tick = signal(0);

  constructor() {
    if (typeof window !== 'undefined' && typeof document !== 'undefined') {
      this.intervalId = setInterval(() => this.tick.update((t) => t + 1), 250);
      document.addEventListener('visibilitychange', this.visibilityHandler);
    }
  }

  ngOnDestroy(): void {
    if (this.intervalId !== undefined) {
      clearInterval(this.intervalId);
      this.intervalId = undefined;
    }
    if (typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', this.visibilityHandler);
    }
  }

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

  now(): number {
    return Date.now() + this.offsetMs;
  }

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
