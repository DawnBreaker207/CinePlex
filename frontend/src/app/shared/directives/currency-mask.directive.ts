import { Directive, ElementRef, HostListener, inject } from '@angular/core';
import { NgControl } from '@angular/forms';

/**
 * Formats VND integer input with dot thousand separators while writing raw numeric value to NgControl.
 */
@Directive({
  selector: 'input[dawnCurrencyMask]',
})
export class CurrencyMaskDirective {
  private readonly el = inject<ElementRef<HTMLInputElement>>(ElementRef);
  private readonly ngControl = inject(NgControl, { optional: true });

  @HostListener('input')
  onInput(): void {
    const input = this.el.nativeElement;
    const digits = input.value.replace(/\D+/g, '');
    if (!digits) {
      input.value = '';
      this.ngControl?.control?.setValue(null, { emitEvent: true });
      return;
    }
    const numeric = Number(digits);
    const formatted = numeric.toLocaleString('vi-VN');
    input.value = formatted;
    this.ngControl?.control?.setValue(numeric, { emitEvent: true });
  }
}
