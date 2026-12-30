import { Directive, ElementRef, HostListener, inject, input } from '@angular/core';

@Directive({
  selector: '[dawnPreventDoubleClick]',
})
export class PreventDoubleClickDirective {
  readonly cooldownMs = input<number>(600);
  private readonly el = inject<ElementRef<HTMLButtonElement>>(ElementRef);
  private locked = false;

  @HostListener('click', ['$event'])
  onClick(event: Event): void {
    if (this.locked) {
      event.preventDefault();
      event.stopImmediatePropagation();
      return;
    }
    this.locked = true;
    const native = this.el.nativeElement;
    native.setAttribute('aria-busy', 'true');
    setTimeout(() => {
      this.locked = false;
      native.removeAttribute('aria-busy');
    }, this.cooldownMs());
  }
}
