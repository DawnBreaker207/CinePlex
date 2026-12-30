import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { DatePipe, CurrencyPipe, registerLocaleData } from '@angular/common';
import localeVi from '@angular/common/locales/vi';
import { TranslateService } from '@ngx-translate/core';
import { NzModalRef, NZ_MODAL_DATA } from 'ng-zorro-antd/modal';
import { NzDrawerRef, NZ_DRAWER_DATA } from 'ng-zorro-antd/drawer';
import { provideNzIcons } from 'ng-zorro-antd/icon';
import { nzIcons } from '../../icons-provider';
import { LUCIDE_ICONS, LucideIconProvider } from 'lucide-angular';
import { LUCIDE_ICONS_MAP } from '../../lucide-icons';
import { NGX_ECHARTS_CONFIG } from 'ngx-echarts';
import { of, Subject } from 'rxjs';

registerLocaleData(localeVi);

export const testProviders = [
  provideHttpClient(),
  provideHttpClientTesting(),
  provideNoopAnimations(),
  provideNzIcons(nzIcons),
  { provide: LUCIDE_ICONS, multi: true, useValue: new LucideIconProvider(LUCIDE_ICONS_MAP) },
  { provide: NGX_ECHARTS_CONFIG, useValue: { renderer: 'svg' } },
  { provide: DatePipe, useValue: { transform: (value: unknown) => value } },
  { provide: CurrencyPipe, useValue: new CurrencyPipe('vi') },
  {
    provide: TranslateService,
    useValue: {
      instant: (key: string) => key,
      get: (key: string) => of(key),
      stream: (key: string) => of(key),
      currentLang: 'vi',
      getCurrentLang: () => 'vi',
      getFallbackLang: () => 'vi',
      addLangs: () => {},
      setDefaultLang: () => {},
      use: () => of(''),
      onTranslationChange: new Subject(),
      onLangChange: new Subject(),
      onDefaultLangChange: new Subject(),
      onFallbackLangChange: new Subject(),
    },
  },
  { provide: NzModalRef, useValue: { close: () => {}, updateConfig: () => {}, getConfig: () => ({ nzData: { showtimes: [] } }), setConfig: () => {}, getContentComponent: () => null, triggerOk: () => {}, triggerCancel: () => {} } },
  { provide: NZ_MODAL_DATA, useValue: {} },
  { provide: NzDrawerRef, useValue: { close: () => {}, updateConfig: () => {} } },
  { provide: NZ_DRAWER_DATA, useValue: {} },
  {
    provide: ActivatedRoute,
    useValue: {
      snapshot: { data: {}, children: [], queryParamMap: convertToParamMap({}), paramMap: convertToParamMap({}) },
      root: { children: [] },
      queryParams: of({}),
      params: of({}),
    },
  },
];
