import { inject, Injectable } from '@angular/core';
import { RxStomp } from '@stomp/rx-stomp';
import { map, retry, shareReplay } from 'rxjs';
import { SocketConfig } from '@core/config/socket.config';
import { AuthService } from '@core/auth/auth.service';
import { RxStompConfig } from '@stomp/rx-stomp';

/**
 * Lazy STOMP socket: does NOT connect in constructor so public Client routes
 * never open a WebSocket. Connects on first watchEvent/send or explicit connect().
 */
@Injectable({
  providedIn: 'root',
})
export class SocketService extends RxStomp {
  private configured = false;
  private readonly authService = inject(AuthService);

  constructor() {
    super();
  }

  ensureConnected(): void {
    if (!this.configured) {
      const config: RxStompConfig = {
        ...SocketConfig,
        connectHeaders: {},
        beforeConnect: async (client) => {
          const token = this.authService.accessToken();
          client.stompClient.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
        },
      };
      this.configure(config);
      this.configured = true;
    }
    if (!this.active) {
      this.activate();
    }
  }

  watchEvent<T>(topic: string) {
    this.ensureConnected();
    return this.watch(topic).pipe(
      map((msg) => JSON.parse(msg.body) as T),
      retry({ delay: 2000, count: 3 }),
      shareReplay({ bufferSize: 1, refCount: true }),
    );
  }

  send(destination: string, body: unknown) {
    this.ensureConnected();
    this.publish({ destination, body: JSON.stringify(body) });
  }

  disconnect() {
    if (this.active) {
      this.deactivate();
    }
  }
}
