import { signalStore, withMethods, patchState } from '@ngrx/signals';
import { TestBed } from '@angular/core/testing';
import { setError, setLoaded, setLoading, withCallState } from './call-state.feature';

describe('withCallState', () => {
  const TestStore = signalStore(
    { providedIn: 'root' },
    withCallState(),
    withMethods((store) => ({
      startLoading: () => patchState(store, setLoading()),
      markLoaded: () => patchState(store, setLoaded()),
      markError: (msg: string) => patchState(store, setError(msg)),
    })),
  );

  it('should initialize with init state', () => {
    TestBed.configureTestingModule({});
    const store = TestBed.inject(TestStore);
    expect(store.callState()).toBe('init');
    expect(store.isLoading()).toBeFalse();
    expect(store.isLoaded()).toBeFalse();
    expect(store.error()).toBeNull();
  });

  it('should expose loading, loaded, and error computed signals', () => {
    TestBed.configureTestingModule({});
    const store = TestBed.inject(TestStore);

    store.startLoading();
    expect(store.isLoading()).toBeTrue();
    expect(store.isLoaded()).toBeFalse();
    expect(store.error()).toBeNull();

    store.markLoaded();
    expect(store.isLoading()).toBeFalse();
    expect(store.isLoaded()).toBeTrue();
    expect(store.error()).toBeNull();

    store.markError('Network failed');
    expect(store.isLoading()).toBeFalse();
    expect(store.isLoaded()).toBeFalse();
    expect(store.error()).toBe('Network failed');
  });
});
