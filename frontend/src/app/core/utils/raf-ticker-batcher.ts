/**
 * Coalesces high-frequency realtime updates (SSE/WS ticks) to one flush per animation frame.
 */
export class RafTickerBatcher<T> {
  private pending: T[] = [];
  private scheduled = false;

  constructor(private readonly onFlush: (batch: T[]) => void) {}

  push(item: T): void {
    this.pending.push(item);
    if (this.scheduled) return;
    this.scheduled = true;
    const schedule =
      typeof requestAnimationFrame === 'function'
        ? requestAnimationFrame
        : (cb: FrameRequestCallback) => setTimeout(() => cb(Date.now()), 16);
    schedule(() => {
      this.scheduled = false;
      const batch = this.pending;
      this.pending = [];
      if (batch.length > 0) this.onFlush(batch);
    });
  }
}
