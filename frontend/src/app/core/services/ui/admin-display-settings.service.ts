import { inject, Injectable, signal } from '@angular/core';
import { AppLang, SettingsService, ThemeMode } from './settings.service';

export type AdminDensity = 'compact' | 'comfortable';

const DENSITY_KEY = 'cineplex.admin.density';
const SIDEBAR_COLLAPSED_KEY = 'cineplex.admin.sidebarCollapsed';

@Injectable({ providedIn: 'root' })
export class AdminDisplaySettingsService {
  private readonly settings = inject(SettingsService);

  readonly density = signal<AdminDensity>(this.readDensity());
  readonly sidebarDefaultCollapsed = signal<boolean>(this.readSidebarCollapsed());

  readonly lang = this.settings.lang;
  readonly themeMode = this.settings.themeMode;
  readonly isDark = this.settings.theme;

  setDensity(density: AdminDensity): void {
    this.density.set(density);
    localStorage.setItem(DENSITY_KEY, density);
  }

  setSidebarDefaultCollapsed(collapsed: boolean): void {
    this.sidebarDefaultCollapsed.set(collapsed);
    localStorage.setItem(SIDEBAR_COLLAPSED_KEY, String(collapsed));
  }

  setThemeMode(mode: ThemeMode): void {
    this.settings.setThemeMode(mode);
  }

  setLang(lang: AppLang): void {
    this.settings.setLang(lang);
  }

  private readDensity(): AdminDensity {
    const saved = localStorage.getItem(DENSITY_KEY);
    return saved === 'compact' ? 'compact' : 'comfortable';
  }

  private readSidebarCollapsed(): boolean {
    return localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === 'true';
  }
}
