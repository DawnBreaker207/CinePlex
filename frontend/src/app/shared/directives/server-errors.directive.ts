import { Directive, effect, input } from '@angular/core';
import { FormGroup } from '@angular/forms';
import { ProblemDetail } from '@core/models/problem-detail.model';

/**
 * Applies backend RFC-7807 / ProblemDetail fieldErrors directly onto matching FormGroup controls.
 */
@Directive({
  selector: 'form[dawnServerErrors]',
})
export class ServerErrorsDirective {
  readonly dawnServerErrors = input<ProblemDetail | null>(null);
  readonly dawnFormGroup = input<FormGroup | null>(null);

  constructor() {
    effect(() => {
      const p = this.dawnServerErrors();
      const fg = this.dawnFormGroup();
      if (!p?.fieldErrors || !fg) return;
      for (const [field, msg] of Object.entries(p.fieldErrors)) {
        const ctrl = fg.get(field);
        if (ctrl) {
          ctrl.setErrors({ ...(ctrl.errors ?? {}), server: msg });
          ctrl.markAsTouched();
        }
      }
    });
  }
}
