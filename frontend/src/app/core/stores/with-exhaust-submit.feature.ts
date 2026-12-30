import { patchState, signalStoreFeature, withMethods, withState } from '@ngrx/signals';

export interface ExhaustSubmitState {
  submitting: boolean;
}

export function withExhaustSubmit() {
  return signalStoreFeature(
    withState<ExhaustSubmitState>({ submitting: false }),
    withMethods((store) => ({
      beginSubmit(): boolean {
        if (store.submitting()) return false;
        patchState(store, { submitting: true });
        return true;
      },
      endSubmit(): void {
        patchState(store, { submitting: false });
      },
    })),
  );
}
