import { TestBed } from '@angular/core/testing';
import {
  HttpClient,
  HttpErrorResponse,
  HttpInterceptorFn,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';

import { AuthInterceptor } from './auth.interceptor';
import { AuthService } from '../auth/auth.service';
import { AuthStore } from '../auth/auth.store';
import { environment } from '@env/environment';

const b64url = (input: string) =>
  btoa(unescape(encodeURIComponent(input)))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');

const makeToken = (expOffsetSec: number) =>
  `${b64url(JSON.stringify({ alg: 'none', typ: 'JWT' }))}.${b64url(
    JSON.stringify({
      sub: 1,
      username: 'admin',
      email: 'admin@cineplex.vn',
      roles: ['ADMIN'],
      exp: Math.floor(Date.now() / 1000) + expOffsetSec,
    }),
  )}.mock-sig`;

const error401 = (message: string) => ({
  body: { code: 'ERROR', message },
  status: 401,
  statusText: 'Unauthorized',
});

describe('AuthInterceptor', () => {
  const interceptor: HttpInterceptorFn = (req, next) =>
    TestBed.runInInjectionContext(() => AuthInterceptor(req, next));

  let authService: AuthService;
  let ctrl: HttpTestingController;
  let authStore: InstanceType<typeof AuthStore>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([AuthInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    authService = TestBed.inject(AuthService);
    ctrl = TestBed.inject(HttpTestingController);
    authStore = TestBed.inject(AuthStore);
  });

  afterEach(() => ctrl.verify());

  it('should be created', () => {
    expect(interceptor).toBeTruthy();
  });

  it('attaches Bearer token from signal to /api requests', () => {
    const token = makeToken(600);
    authService.setAccessToken(token);
    const http = TestBed.inject(HttpClient);

    http.get('/api/v1/movie').subscribe();

    const req = ctrl.expectOne('/api/v1/movie');
    expect(req.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    req.flush({ code: 'OK', message: 'success', data: [] });
  });

  it('on 401 expired → silent refresh → retries the request with new token', () => {
    authService.setAccessToken(makeToken(-10));
    const http = TestBed.inject(HttpClient);
    const newToken = makeToken(600);

    http.get('/api/v1/movie').subscribe();

    ctrl
      .expectOne('/api/v1/movie')
      .flush(error401('Access token expired').body, { status: 401, statusText: 'Unauthorized' });

    const refresh = ctrl.expectOne(`${environment.apiUrl}/auth/refresh-token`);
    refresh.flush({
      code: 'OK',
      message: 'success',
      data: { accessToken: newToken },
    });
    // silentRefresh also resolves the userId by email.
    ctrl.expectOne(`${environment.apiUrl}/user/email/admin@cineplex.vn`).flush({
      code: 'OK',
      message: 'success',
      data: { userId: 1, username: 'admin', email: 'admin@cineplex.vn' },
    });

    const retried = ctrl.expectOne('/api/v1/movie');
    expect(retried.request.headers.get('Authorization')).toBe(
      `Bearer ${newToken}`,
    );
    retried.flush({ code: 'OK', message: 'success', data: [] });

    expect(authService.accessToken()).toBe(newToken);
  });

  it('on 401 with invalid/not-found message → clearSession immediately, no refresh, no retry', () => {
    authService.setAccessToken(makeToken(600));
    const http = TestBed.inject(HttpClient);
    const clearSpy = spyOn(authStore, 'clearSession');

    let errored = false;
    http.get('/api/v1/movie').subscribe({ error: () => (errored = true) });

    ctrl.expectOne('/api/v1/movie').flush(error401('Refresh token not found').body, { status: 401, statusText: 'Unauthorized' });

    expect(errored).toBeTrue();
    ctrl.expectNone(`${environment.apiUrl}/auth/refresh-token`);
    expect(clearSpy).toHaveBeenCalled();
    expect(authService.accessToken()).toBeNull();
  });

  it('on refresh failure → clearSession and propagate the original error without hanging concurrent callers', () => {
    authService.setAccessToken(makeToken(-10));
    const http = TestBed.inject(HttpClient);
    const clearSpy = spyOn(authStore, 'clearSession');

    const statuses: number[] = [];
    http
      .get('/api/v1/movie')
      .subscribe({ error: (e: HttpErrorResponse) => statuses.push(e.status) });
    http
      .get('/api/v1/theater')
      .subscribe({ error: (e: HttpErrorResponse) => statuses.push(e.status) });

    ctrl.expectOne('/api/v1/movie').flush(error401('Access token expired').body, { status: 401, statusText: 'Unauthorized' });
    ctrl.expectOne('/api/v1/theater').flush(error401('Access token expired').body, { status: 401, statusText: 'Unauthorized' });
    ctrl
      .expectOne(`${environment.apiUrl}/auth/refresh-token`)
      .flush(error401('Refresh token expired').body, { status: 401, statusText: 'Unauthorized' });

    expect(statuses).toEqual([401, 401]);
    expect(clearSpy).toHaveBeenCalled();
    expect(authService.accessToken()).toBeNull();
  });

  it('does NOT refresh on 401 from login request', () => {
    const http = TestBed.inject(HttpClient);
    let capturedStatus = 0;
    http
      .post('/api/v1/auth/login', {})
      .subscribe({ error: (e: HttpErrorResponse) => (capturedStatus = e.status) });

    ctrl
      .expectOne('/api/v1/auth/login')
      .flush(error401('Sai email hoặc mật khẩu').body, { status: 401, statusText: 'Unauthorized' });

    ctrl.expectNone(`${environment.apiUrl}/auth/refresh-token`);
    expect(capturedStatus).toBe(401);
  });
});
