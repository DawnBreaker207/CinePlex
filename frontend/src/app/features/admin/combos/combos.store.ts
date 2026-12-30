import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withState,
} from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';
import { pipe, switchMap, tap } from 'rxjs';
import {
  AdminComboDto,
  AdminComboPayload,
  CounterOpsService,
} from '@domain/reservation/data-access/counter-ops.service';
import {
  setError,
  setLoaded,
  setLoading,
  withCallState,
} from '@core/stores/call-state.feature';
import { withExhaustSubmit } from '@core/stores/with-exhaust-submit.feature';
import { errorMessage } from '@shared/utils/error.helper';

export interface CombosState {
  combos: AdminComboDto[];
  query: string;
}

export const CombosStore = signalStore(
  { providedIn: 'root' },
  withState<CombosState>({ combos: [], query: '' }),
  withCallState(),
  withExhaustSubmit(),
  withComputed(({ combos, query }) => ({
    activeCount: computed(() => combos().filter((c) => c.isActive).length),
    filteredCombos: computed(() => {
      const q = query().trim().toLowerCase();
      if (!q) return combos();
      return combos().filter(
        (c) =>
          c.code.toLowerCase().includes(q) ||
          c.name.toLowerCase().includes(q) ||
          (c.description ?? '').toLowerCase().includes(q),
      );
    }),
  })),
  withMethods((store, ops = inject(CounterOpsService)) => ({
    setQuery(query: string): void {
      patchState(store, { query });
    },
    load: rxMethod<void>(
      pipe(
        tap(() => patchState(store, setLoading())),
        switchMap(() =>
          ops.listAdminCombos().pipe(
            tapResponse({
              next: (combos) => patchState(store, { combos }, setLoaded()),
              error: (err) => patchState(store, setError(errorMessage(err))),
            }),
          ),
        ),
      ),
    ),
    save(
      id: number | null,
      payload: AdminComboPayload,
      onSuccess: () => void,
      onError: (msg: string) => void,
    ): void {
      if (!store.beginSubmit()) return;
      const call = id ? ops.updateCombo(id, payload) : ops.createCombo(payload);
      call.subscribe({
        next: (saved) => {
          patchState(store, {
            combos: id
              ? store.combos().map((c) => (c.id === saved.id ? saved : c))
              : [...store.combos(), saved],
          });
          store.endSubmit();
          onSuccess();
        },
        error: (err) => {
          store.endSubmit();
          onError(errorMessage(err));
        },
      });
    },
    toggleActive(
      item: AdminComboDto,
      active: boolean,
      onError: (msg: string) => void,
    ): void {
      // Optimistic toggle with explicit rollback if API rejects.
      const prev = item.isActive;
      patchState(store, {
        combos: store.combos().map((c) =>
          c.id === item.id ? { ...c, isActive: active } : c,
        ),
      });
      ops.updateComboStatus(item.id, active).subscribe({
        next: (updated) => {
          patchState(store, {
            combos: store.combos().map((c) => (c.id === updated.id ? updated : c)),
          });
        },
        error: (err) => {
          patchState(store, {
            combos: store.combos().map((c) =>
              c.id === item.id ? { ...c, isActive: prev } : c,
            ),
          });
          onError(errorMessage(err));
        },
      });
    },
  })),
);
