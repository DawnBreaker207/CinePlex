import { Injectable, inject, DestroyRef } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { debounceTime } from 'rxjs';

/**
 * Debounced form draft persistence service.
 * Protects users from accidental page reloads or browser crashes when filling long admin forms
 * (e.g., adding movies, composing articles, managing theater rooms).
 */
@Injectable({ providedIn: 'root' })
export class FormDraftService {
  private readonly destroyRef = inject(DestroyRef);
  private readonly DEBOUNCE_MS = 1000;

  /**
   * Watches form changes and auto-saves to storage after debounce.
   */
  watch(
    key: string,
    form: FormGroup,
    destroyRef?: DestroyRef,
    storage: Storage = localStorage,
  ): void {
    form.valueChanges
      .pipe(debounceTime(this.DEBOUNCE_MS), takeUntilDestroyed(destroyRef ?? this.destroyRef))
      .subscribe((value) => {
        try {
          storage.setItem(`cineplex_draft:${key}`, JSON.stringify(value));
        } catch {
          // Quota exceeded: ignore silently
        }
      });
  }

  /**
   * Restores previously saved draft data for a form key.
   */
  restore<T>(key: string, storage: Storage = localStorage): T | null {
    try {
      const raw = storage.getItem(`cineplex_draft:${key}`);
      return raw ? (JSON.parse(raw) as T) : null;
    } catch {
      return null;
    }
  }

  /**
   * Clears the saved draft once form is successfully submitted.
   */
  clear(key: string, storage: Storage = localStorage): void {
    try {
      storage.removeItem(`cineplex_draft:${key}`);
    } catch {
      // Ignore
    }
  }
}
