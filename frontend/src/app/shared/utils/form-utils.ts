import { AbstractControl, FormGroup } from '@angular/forms';
import { effect, Injector, Signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { ModalButtonOptions } from 'ng-zorro-antd/modal';
import { debounceTime, distinctUntilChanged, map, Observable } from 'rxjs';

export const markFormTouched = (form: FormGroup): void => {
  Object.keys(form.controls).forEach((key) =>
    form.get(key)?.markAllAsTouched(),
  );
};

export const disableForm = (form: FormGroup): void => {
  Object.keys(form.controls).forEach((key) => form.get(key)?.disable());
};

export const debouncedSearch = (
  control: AbstractControl,
  debounceMs: number,
): Observable<string> =>
  control.valueChanges.pipe(
    debounceTime(debounceMs),
    map((v) => (typeof v === 'string' ? v.trim() : '')),
    distinctUntilChanged(),
  );

export function watchSaveState(
  injector: Injector,
  saving: Signal<boolean>,
  error: Signal<string | null>,
  onSuccess: () => void,
  onError: (error: string) => void,
): void {
  let wasSaving = false;
  effect(
    () => {
      const isSaving = saving();
      const err = error();
      if (isSaving) {
        wasSaving = true;
        return;
      }
      if (!wasSaving) return;
      wasSaving = false;
      if (err) {
        onError(err);
      } else {
        onSuccess();
      }
    },
    { injector },
  );
}

interface ModalFormComponent {
  form: FormGroup;
  submitting: () => boolean;
  submit: () => void;
}

export const saveFooter = <T,>(
  translate: TranslateService,
): ModalButtonOptions<T>[] => [
  {
    label: translate.instant('common.save'),
    type: 'primary',
    onClick: (form) => {
      const f = form as ModalFormComponent | undefined;
      if (f?.form.valid && !f.submitting()) {
        f.submit();
      }
    },
  },
];
