import { environment } from '@env/environment';

export interface RuntimeConfig {
  apiUrl: string;
  wsUrl?: string;
}

function alignLocalhostOrigin(url: string): string {
  if (typeof window === 'undefined') {
    return url;
  }
  const host = window.location.hostname;
  if (host === '127.0.0.1' && url.startsWith('http://localhost:')) {
    return url.replace('http://localhost:', 'http://127.0.0.1:');
  }
  if (host === 'localhost' && url.startsWith('http://127.0.0.1:')) {
    return url.replace('http://127.0.0.1:', 'http://localhost:');
  }
  return url;
}

const initialApiUrl = alignLocalhostOrigin(environment.apiUrl);
(environment as { apiUrl: string }).apiUrl = initialApiUrl;

const config: RuntimeConfig = {
  apiUrl: initialApiUrl,
};

export async function loadRuntimeConfig(): Promise<void> {
  if (typeof window === 'undefined' || typeof fetch !== 'function') {
    return;
  }
  try {
    const res = await fetch('/assets/config.json', { cache: 'no-store' });
    if (!res.ok) {
      return;
    }
    const parsed = (await res.json()) as Partial<RuntimeConfig>;
    if (parsed.apiUrl && parsed.apiUrl.trim().length > 0) {
      const normalized = alignLocalhostOrigin(parsed.apiUrl.trim().replace(/\/+$/, ''));
      config.apiUrl = normalized;
      // Keep environment.apiUrl aligned so existing services pick up runtime overrides.
      (environment as { apiUrl: string }).apiUrl = normalized;
    }
    if (parsed.wsUrl && parsed.wsUrl.trim().length > 0) {
      config.wsUrl = parsed.wsUrl.trim().replace(/\/+$/, '');
    }
  } catch {
    // Local ng serve falls back to environment.ts
  }
}

export function getRuntimeConfig(): RuntimeConfig {
  return config;
}

export function getWsUrl(): string {
  if (config.wsUrl) return config.wsUrl;
  const apiUrl = config.apiUrl;
  if (apiUrl.startsWith('http://') || apiUrl.startsWith('https://')) {
    return apiUrl.replace(/\/api\/v\d+\/?$/, '') + '/ws';
  }
  if (typeof window !== 'undefined') {
    return `${window.location.origin}/ws`;
  }
  return '/ws';
}
