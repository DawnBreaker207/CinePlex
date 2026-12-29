import { computed, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import {
  patchState,
  signalStore,
  withComputed,
  withHooks,
  withMethods,
  withState,
} from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { catchError, finalize, of, pipe, switchMap, tap } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { Jwt, RefreshToken } from '@core/models/jwt.model';
import { ToastService } from '@core/services/toast/toast.service';
import {
  setError,
  setLoaded,
  setLoading,
  withCallState,
} from '@core/stores/call-state.feature';
import { LoginRequest, RegisterRequest } from '@domain/user/models/user.model';
import { errorMessage } from '@shared/utils/error.helper';

export interface AuthState {
  jwt: Jwt | null;
  token: RefreshToken | null;
  userId: number | null;
  email: string | null;
}

const initialState: AuthState = {
  jwt: null,
  token: null,
  userId: null,
  email: null,
};

export const AuthStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withCallState(),
  withComputed((store) => ({
    loading: store.isLoading,
    accessToken: computed(() => store.jwt()?.accessToken ?? null),
    username: computed(() => store.jwt()?.username),
    isAuthenticated: computed(() => !!store.jwt() && !!store.jwt()?.accessToken),
  })),
  withMethods(
    (
      store,
      authService = inject(AuthService),
      toastService = inject(ToastService),
      translate = inject(TranslateService),
      router = inject(Router),
    ) => {
      const showToast = (key: string, type: 'success' | 'error' = 'success') => {
        toastService.createNotification({
          title: translate.instant('auth.toast.success'),
          message: translate.instant(key),
          type,
        });
      };

      const setSession = (jwt: Jwt) => {
        patchState(
          store,
          {
            jwt,
            email: jwt.email,
            userId: jwt.userId,
          },
          setLoaded(),
        );
      };

      const clearSession = () => {
        patchState(store, { ...initialState }, setLoaded());
      };

      return {
        setSession,
        clearSession,

        register: rxMethod<RegisterRequest>(
          pipe(
            tap(() => patchState(store, setLoading())),
            switchMap((user) =>
              authService.register(user).pipe(
                tap(() => {
                  showToast('auth.toast.registerSuccess');
                  patchState(store, setLoaded());
                }),
                catchError((err) => {
                  patchState(store, setError(errorMessage(err)));
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        login: rxMethod<LoginRequest>(
          pipe(
            tap(() => patchState(store, setLoading())),
            switchMap((user) =>
              authService.login(user).pipe(
                tap((jwt) => {
                  if (!jwt || !jwt.accessToken) {
                    patchState(store, setError('Invalid JWT response'));
                    return;
                  }
                  showToast('auth.toast.loginSuccess');
                  setSession(jwt);
                  const rawReturn =
                    router.routerState.snapshot.root.queryParams['returnUrl'];
                  const safeReturn =
                    typeof rawReturn === 'string' &&
                    rawReturn.startsWith('/') &&
                    !rawReturn.startsWith('//') &&
                    !rawReturn.startsWith('/login')
                      ? rawReturn
                      : '/home';
                  router.navigateByUrl(safeReturn);
                }),
                catchError((err) => {
                  patchState(store, setError(errorMessage(err)));
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        logout: rxMethod<void>(
          pipe(
            tap(() => patchState(store, setLoading())),
            switchMap(() =>
              authService.logout().pipe(
                tap(() => showToast('auth.toast.logoutSuccess')),
                catchError(() => of(null)),
                finalize(() => {
                  clearSession();
                  router.navigate(['/home']);
                }),
              ),
            ),
          ),
        ),
      };
    },
  ),
  withHooks({
    onInit(store) {
      const authService = inject(AuthService);
      const destroyRef = inject(DestroyRef);

      const existing = authService.accessToken();
      if (existing) {
        const payload = authService.getFromToken(existing);
        if (payload) {
          const parsedId =
            typeof payload.uid === 'number'
              ? payload.uid
              : Number.isFinite(Number(payload.sub))
                ? Number(payload.sub)
                : 0;
          store.setSession({
            userId: parsedId,
            username: payload.username ?? payload.sub ?? '',
            email: payload.email ?? '',
            accessToken: existing,
          });
        } else {
          store.clearSession();
        }
      }

      authService.sessionCleared$
        .pipe(takeUntilDestroyed(destroyRef))
        .subscribe(() => store.clearSession());

      authService.sessionRestored$
        .pipe(takeUntilDestroyed(destroyRef))
        .subscribe((jwt) => store.setSession(jwt));
    },
  }),
);
