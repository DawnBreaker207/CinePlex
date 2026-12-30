import {
  ApplicationConfig,
  ErrorHandler,
  importProvidersFrom,
  inject,
  LOCALE_ID,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import {
  provideRouter,
  Router,
  TitleStrategy,
  withComponentInputBinding,
  withInMemoryScrolling,
  withNavigationErrorHandler,
  withPreloading,
  withRouterConfig,
  withViewTransitions,
} from '@angular/router';
import { catchError, firstValueFrom, of, timeout } from 'rxjs';
import { SelectivePreloadingStrategy } from '@core/config/selective-preloading.strategy';
import { loadRuntimeConfig } from '@core/config/runtime-config';
import { routes } from './app.routes';
import { AuthService } from '@core/auth/auth.service';
import { AuthStore } from '@core/auth/auth.store';
import { nzIcons } from './icons-provider';
import { provideNzIcons } from 'ng-zorro-antd/icon';
import { vi_VN, provideNzI18n } from 'ng-zorro-antd/i18n';
import {
  CommonModule,
  CurrencyPipe,
  registerLocaleData,
} from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { NgxEchartsModule } from 'ngx-echarts';
import { LucideAngularModule } from 'lucide-angular';
import { LUCIDE_ICONS_MAP } from './lucide-icons';
import localVi from '@angular/common/locales/vi';
import { provideNzConfig, NzConfig } from 'ng-zorro-antd/core/config';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { NzModalModule } from 'ng-zorro-antd/modal';

const nzConfig: NzConfig = {
  theme: {
    primaryColor: '#e11d48',
  },
  message: {
    nzTop: 72,
  },
  notification: {
    nzTop: 72,
    nzMaxStack: 4,
    nzPauseOnHover: true,
  },
};
import { AuthInterceptor } from '@core/interceptors/auth.interceptor';
import { CacheInterceptor } from '@core/interceptors/cache.interceptor';
import { ErrorInterceptor } from '@core/interceptors/error.interceptor';
import { loadingInterceptor } from '@core/interceptors/loading.interceptor';
import { retryInterceptor } from '@core/interceptors/retry.interceptor';
import { GlobalErrorHandler } from '@core/services/error/global-error.handler';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';
import { provideTranslateService } from '@ngx-translate/core';
import { SettingsService } from '@core/services/ui/settings.service';
import { AppTitleStrategy } from '@core/config/title-strategy';
import { provideMarkdown } from 'ngx-markdown';

registerLocaleData(localVi);
export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    CurrencyPipe,
    CurrencyFormatPipe,
    provideZonelessChangeDetection(),
    provideHttpClient(
      withFetch(),
      withInterceptors([
        loadingInterceptor,
        retryInterceptor,
        AuthInterceptor,
        CacheInterceptor,
        ErrorInterceptor,
      ]),
    ),
    provideRouter(
      routes,
      withRouterConfig({ paramsInheritanceStrategy: 'always' }),
      withInMemoryScrolling({
        anchorScrolling: 'enabled',
        scrollPositionRestoration: 'enabled',
      }),
      withComponentInputBinding(),
      withViewTransitions(),
      withPreloading(SelectivePreloadingStrategy),
      withNavigationErrorHandler(() => {
        inject(Router).navigate(['/errors/500']);
      }),
    ),
    provideNzIcons(nzIcons),
    provideNzI18n(vi_VN),
    provideNzConfig(nzConfig),
    importProvidersFrom(NzModalModule),
    provideAppInitializer(async () => {
      // Call all inject() BEFORE the first await to stay inside Angular's injection context (NG0203).
      const authService = inject(AuthService);
      // Ensure AuthStore subscribes to sessionRestored$ before silentRefresh() emits.
      inject(AuthStore);
      inject(SettingsService);
      await loadRuntimeConfig();
      // Restore session after F5: valid httpOnly cookie refetches access token.
      // Bounded by 8s timeout so slow dev reloads never cancel an in-flight rotation mid-way.
      await firstValueFrom(
        authService.silentRefresh().pipe(
          timeout(8000),
          catchError(() => of(null)),
        ),
      );
    }),
    provideTranslateService({
      fallbackLang: 'vi',
      loader: provideTranslateHttpLoader({
        prefix: '/i18n/',
        suffix: '.json',
      }),
    }),
    importProvidersFrom(
      NgxEchartsModule.forRoot({
        echarts: () => import('echarts'),
      }),
    ),
    importProvidersFrom(
      CommonModule,
      FormsModule,
      ReactiveFormsModule,
      LucideAngularModule.pick(LUCIDE_ICONS_MAP),
    ),
    { provide: LOCALE_ID, useValue: 'vi' },
    { provide: ErrorHandler, useClass: GlobalErrorHandler },
    { provide: TitleStrategy, useClass: AppTitleStrategy },
    provideMarkdown(),
    provideAnimationsAsync(),
  ],
};
