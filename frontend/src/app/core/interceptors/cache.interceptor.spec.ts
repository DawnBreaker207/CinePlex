import { TestBed } from '@angular/core/testing';
import {
  HttpClient,
  HttpContext,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';

import { CacheInterceptor, clearHttpCache } from './cache.interceptor';
import { BYPASS_CACHE } from '@core/constants/http-context.tokens';

describe('CacheInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    clearHttpCache();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([CacheInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    ctrl.verify();
    clearHttpCache();
  });

  it('caches GET responses and serves subsequent calls from memory', () => {
    let first: unknown;
    let second: unknown;
    http.get('/api/v1/movie').subscribe((r) => (first = r));
    ctrl.expectOne('/api/v1/movie').flush({ data: [1] });

    http.get('/api/v1/movie').subscribe((r) => (second = r));
    ctrl.expectNone('/api/v1/movie');

    expect(first).toEqual({ data: [1] });
    expect(second).toEqual({ data: [1] });
  });

  it('deduplicates concurrent in-flight GET requests', () => {
    const results: unknown[] = [];
    http.get('/api/v1/theater').subscribe((r) => results.push(r));
    http.get('/api/v1/theater').subscribe((r) => results.push(r));

    const req = ctrl.expectOne('/api/v1/theater');
    req.flush({ data: ['A'] });

    expect(results).toEqual([{ data: ['A'] }, { data: ['A'] }]);
  });

  it('invalidates cached resource on mutating POST/PUT/DELETE', () => {
    http.get('/api/v1/movie').subscribe();
    ctrl.expectOne('/api/v1/movie').flush({ data: ['old'] });

    http.post('/api/v1/movie', { title: 'New' }).subscribe();
    ctrl.expectOne('/api/v1/movie').flush({ data: 'ok' });

    let fresh: unknown;
    http.get('/api/v1/movie').subscribe((r) => (fresh = r));
    ctrl.expectOne('/api/v1/movie').flush({ data: ['new'] });
    expect(fresh).toEqual({ data: ['new'] });
  });

  it('respects BYPASS_CACHE context token', () => {
    http.get('/api/v1/movie').subscribe();
    ctrl.expectOne('/api/v1/movie').flush({ data: ['cached'] });

    let fresh: unknown;
    http
      .get('/api/v1/movie', {
        context: new HttpContext().set(BYPASS_CACHE, true),
      })
      .subscribe((r) => (fresh = r));
    ctrl.expectOne('/api/v1/movie').flush({ data: ['fresh'] });
    expect(fresh).toEqual({ data: ['fresh'] });
  });
});
