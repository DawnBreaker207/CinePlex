import { inject, Injectable, NgZone } from '@angular/core';
import { Observable } from 'rxjs';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ZombieSocketWatchdog } from './realtime-resilience';

export interface SseEvent {
  event: string;
  data: unknown;
}

@Injectable({
  providedIn: 'root',
})
export class SseService {
  get URL(): string {
    return `${getRuntimeConfig().apiUrl}/notification/subscribe/showtime`;
  }
  private zone = inject(NgZone);
  private readonly WATCHDOG_TIMEOUT_MS = 45_000;

  connect(id: string | number, userId: number): Observable<SseEvent> {
    return new Observable((observer) => {
      const clientId = `${userId}_${Math.random().toString(36).substring(3, 9)}`;
      const url = `${this.URL}/${id}?clientId=${clientId}`;

      let source: EventSource | null = null;
      let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
      let closed = false;
      let attempt = 0;

      const watchdog = new ZombieSocketWatchdog(this.WATCHDOG_TIMEOUT_MS, () => {
        if (closed) return;
        source?.close();
        scheduleReconnect();
      });

      const handleEvent = (eventName: string, data: string) => {
        watchdog.touch();
        attempt = 0;
        this.zone.run(() => {
          try {
            const parsedData = JSON.parse(data);
            observer.next({ event: eventName, data: parsedData });
          } catch {
            observer.next({ event: eventName, data });
          }
        });
      };

      const scheduleReconnect = () => {
        if (closed || reconnectTimer !== null) return;
        const delayMs = Math.min(15_000, 1000 * Math.pow(2, attempt));
        attempt++;
        reconnectTimer = setTimeout(() => {
          reconnectTimer = null;
          if (!closed) openStream();
        }, delayMs);
      };

      const openStream = () => {
        source = new EventSource(url);
        watchdog.start();

        source.addEventListener('SEAT_STATE_INIT', (e: MessageEvent) =>
          handleEvent('SEAT_STATE_INIT', e.data),
        );
        source.addEventListener('SEAT_HOLD', (e: MessageEvent) =>
          handleEvent('SEAT_HOLD', e.data),
        );
        source.addEventListener('SEAT_RELEASE', (e: MessageEvent) =>
          handleEvent('SEAT_RELEASE', e.data),
        );
        source.addEventListener('CONNECTED', () => {
          watchdog.touch();
          attempt = 0;
        });
        source.addEventListener('HEARTBEAT', () => {
          watchdog.touch();
        });

        source.onmessage = (event) => {
          watchdog.touch();
          this.zone.run(() => {
            try {
              observer.next({
                event: 'message',
                data: JSON.parse(event.data),
              });
            } catch {
              observer.next({
                event: 'message',
                data: event.data,
              });
            }
          });
        };

        source.onerror = () => {
          if (source?.readyState === EventSource.CLOSED && !closed) {
            watchdog.stop();
            scheduleReconnect();
          }
        };
      };

      openStream();

      return () => {
        closed = true;
        watchdog.stop();
        if (reconnectTimer !== null) {
          clearTimeout(reconnectTimer);
        }
        source?.close();
      };
    });
  }
}
