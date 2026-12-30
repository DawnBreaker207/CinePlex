import { isPlatformBrowser } from '@angular/common';
import { inject, Injectable, InjectionToken, PLATFORM_ID } from '@angular/core';

export const SAFE_STORAGE_PREFIX = new InjectionToken<string>('SAFE_STORAGE_PREFIX', {
  providedIn: 'root',
  factory: () => 'cineplex.',
});

/**
 * SSR-safe & Private-Mode-safe wrapper over localStorage / sessionStorage.
 */
@Injectable({ providedIn: 'root' })
export class SafeStorageService {
  private readonly platformId = inject(PLATFORM_ID);
  private readonly prefix = inject(SAFE_STORAGE_PREFIX);

  private storage(kind: 'local' | 'session'): Storage | null {
    if (!isPlatformBrowser(this.platformId)) return null;
    try {
      return kind === 'local' ? window.localStorage : window.sessionStorage;
    } catch {
      return null;
    }
  }

  private key(name: string): string {
    return name.startsWith(this.prefix) ? name : `${this.prefix}${name}`;
  }

  get(name: string, kind: 'local' | 'session' = 'local'): string | null {
    const store = this.storage(kind);
    if (!store) return null;
    try {
      return store.getItem(this.key(name));
    } catch {
      return null;
    }
  }

  set(name: string, value: string, kind: 'local' | 'session' = 'local'): void {
    const store = this.storage(kind);
    if (!store) return;
    try {
      store.setItem(this.key(name), value);
    } catch {
      // Ignore quota / private mode errors.
    }
  }

  remove(name: string, kind: 'local' | 'session' = 'local'): void {
    const store = this.storage(kind);
    if (!store) return;
    try {
      store.removeItem(this.key(name));
    } catch {
      // Ignore storage errors.
    }
  }

  getJson<T>(name: string, fallback: T, kind: 'local' | 'session' = 'local'): T {
    const raw = this.get(name, kind);
    if (raw === null) return fallback;
    try {
      return JSON.parse(raw) as T;
    } catch {
      return fallback;
    }
  }

  setJson<T>(name: string, value: T, kind: 'local' | 'session' = 'local'): void {
    try {
      this.set(name, JSON.stringify(value), kind);
    } catch {
      // Ignore serialization errors.
    }
  }
}
