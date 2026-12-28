import { environment } from '@env/environment';

export interface RuntimeConfig {
  apiUrl: string;
}

const config: RuntimeConfig = {
  apiUrl: environment.apiUrl,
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
      config.apiUrl = parsed.apiUrl.trim();
    }
  } catch {
    // Local ng serve falls back to environment.ts
  }
}

export function getRuntimeConfig(): RuntimeConfig {
  return config;
}
