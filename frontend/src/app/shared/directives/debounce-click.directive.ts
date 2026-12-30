import { Directive, HostListener, input, OnDestroy, output } from '@angular/core';

@Directive({
  selector: '[dawnDebounceClick]',
})
export class DebounceClickDirective implements OnDestroy {
  readonly debounceMs = input<number>(300);
  readonly debouncedClick = output<Event>();
  private timer: ReturnType<typeof setTimeout> | null = null;

  @HostListener('click', ['$event'])
  onClick(event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    if (this.timer) clearTimeout(this.timer);
    this.timer = setTimeout(() => this.debouncedClick.emit(event), this.debounceMs());
  }

  ngOnDestroy(): void {
    if (this.timer) clearTimeout(this.timer);
  }
}
