import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { NzI18nService } from 'ng-zorro-antd/i18n';
import { AdminDisplaySettingsService } from './admin-display-settings.service';

describe('AdminDisplaySettingsService', () => {
  let service: AdminDisplaySettingsService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        { provide: TranslateService, useValue: { use: jasmine.createSpy('use') } },
        { provide: NzI18nService, useValue: { setLocale: jasmine.createSpy('setLocale') } },
      ],
    });
    service = TestBed.inject(AdminDisplaySettingsService);
  });

  it('defaults to comfortable density and expanded sidebar', () => {
    expect(service.density()).toBe('comfortable');
    expect(service.sidebarDefaultCollapsed()).toBe(false);
  });

  it('persists density and sidebar default', () => {
    service.setDensity('compact');
    service.setSidebarDefaultCollapsed(true);

    expect(service.density()).toBe('compact');
    expect(localStorage.getItem('cineplex.admin.density')).toBe('compact');
    expect(service.sidebarDefaultCollapsed()).toBe(true);
    expect(localStorage.getItem('cineplex.admin.sidebarCollapsed')).toBe('true');
  });

  it('restores stored admin preferences', () => {
    localStorage.setItem('cineplex.admin.density', 'compact');
    localStorage.setItem('cineplex.admin.sidebarCollapsed', 'true');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: TranslateService, useValue: { use: jasmine.createSpy('use') } },
        { provide: NzI18nService, useValue: { setLocale: jasmine.createSpy('setLocale') } },
      ],
    });
    const restored = TestBed.inject(AdminDisplaySettingsService);
    expect(restored.density()).toBe('compact');
    expect(restored.sidebarDefaultCollapsed()).toBe(true);
  });
});
