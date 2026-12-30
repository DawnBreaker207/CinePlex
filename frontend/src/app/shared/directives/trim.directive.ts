import { Directive, HostListener, inject } from '@angular/core';
import { NgControl } from '@angular/forms';

@Directive({
  selector: 'input[dawnTrim], textarea[dawnTrim]',
})
export class TrimDirective {
  private readonly ngControl = inject(NgControl, { optional: true });

  @HostListener('blur', ['$event'])
  onBlur(event: Event): void {
    const target = event.target as HTMLInputElement | HTMLTextAreaElement | null;
    if (!target) return;
    const trimmed = target.value.trim();
    if (trimmed !== target.value) {
      target.value = trimmed;
      this.ngControl?.control?.setValue(trimmed);
    }
  }
}
