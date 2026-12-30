import { inject, Injectable, signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { NzI18nService, en_US, vi_VN } from 'ng-zorro-antd/i18n';
import { NzConfigService } from 'ng-zorro-antd/core/config';

export type AppLang = 'vi' | 'en';
export type ThemeMode = 'light' | 'dark' | 'system';

const LANG_KEY = 'cineplex.lang';
const THEME_KEY = 'cineplex.theme';

@Injectable({ providedIn: 'root' })
export class SettingsService {
  private translate = inject(TranslateService);
  private nzI18n = inject(NzI18nService);
  private nzConfig = inject(NzConfigService);
  private mediaQuery =
    typeof window !== 'undefined' && window.matchMedia
      ? window.matchMedia('(prefers-color-scheme: dark)')
      : null;

  readonly lang = signal<AppLang>('vi');
  readonly themeMode = signal<ThemeMode>('light');
  readonly theme = signal(false);

  constructor() {
    this.lang.set(this.readLang());
    const mode = this.readThemeMode();
    this.themeMode.set(mode);
    this.theme.set(this.resolveDark(mode));
    this.mediaQuery?.addEventListener('change', () => {
      if (this.themeMode() === 'system') {
        this.theme.set(this.resolveDark('system'));
        this.apply();
      }
    });
    this.apply();
  }

  setLang(lang: AppLang): void {
    this.lang.set(lang);
    localStorage.setItem(LANG_KEY, lang);
    this.apply();
  }

  setThemeMode(mode: ThemeMode): void {
    this.themeMode.set(mode);
    localStorage.setItem(THEME_KEY, mode);
    this.theme.set(this.resolveDark(mode));
    this.apply();
  }

  toggleTheme(): void {
    this.setThemeMode(this.theme() ? 'light' : 'dark');
  }

  private apply(): void {
    this.translate.use(this.lang());
    this.nzI18n.setLocale(this.lang() === 'vi' ? vi_VN : en_US);
    const isDark = this.theme();
    document.documentElement.lang = this.lang();
    document.documentElement.classList.toggle('dark', isDark);
    this.nzConfig.set('theme', {
      primaryColor: '#e11d48',
    });
  }

  private readLang(): AppLang {
    const saved = localStorage.getItem(LANG_KEY);
    return saved === 'en' ? 'en' : 'vi';
  }

  private readThemeMode(): ThemeMode {
    const saved = localStorage.getItem(THEME_KEY);
    if (saved === 'dark' || saved === 'system') return saved;
    return 'light';
  }

  private resolveDark(mode: ThemeMode): boolean {
    if (mode === 'dark') return true;
    if (mode === 'system') return Boolean(this.mediaQuery?.matches);
    return false;
  }
}

