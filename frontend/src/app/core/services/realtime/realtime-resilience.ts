/**
 * Zombie-Socket Watchdog: triggers `onZombie()` when no SSE frame or heartbeat
 * arrives within `timeoutMs`, allowing active reconnect + snapshot resync.
 */
export class ZombieSocketWatchdog {
  private timer: ReturnType<typeof setTimeout> | null = null;
  private stopped = false;

  constructor(
    private readonly timeoutMs: number,
    private readonly onZombie: () => void,
  ) {}

  start(): void {
    this.stopped = false;
    this.touch();
  }

  touch(): void {
    if (this.stopped) return;
    this.clearTimer();
    this.timer = setTimeout(() => {
      if (!this.stopped) {
        this.onZombie();
      }
    }, this.timeoutMs);
  }

  stop(): void {
    this.stopped = true;
    this.clearTimer();
  }

  private clearTimer(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }
}
