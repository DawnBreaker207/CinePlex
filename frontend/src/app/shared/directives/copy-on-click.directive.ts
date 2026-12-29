import { Directive, HostListener, inject, input } from '@angular/core';
import { ToastService } from '@core/services/toast/toast.service';

@Directive({
  selector: '[dawnCopyOnClick]',
})
export class CopyOnClickDirective {
  readonly text = input.required<string>({ alias: 'dawnCopyOnClick' });
  readonly toastMessage = input<string>('Đã sao chép vào clipboard');
  private readonly toast = inject(ToastService);

  @HostListener('click')
  async copy(): Promise<void> {
    const value = this.text();
    if (!value || typeof navigator === 'undefined' || !navigator.clipboard) return;
    try {
      await navigator.clipboard.writeText(value);
      this.toast.createNotification({
        type: 'success',
        title: 'Clipboard',
        message: this.toastMessage(),
      });
    } catch {
      // Clipboard permission denied — ignore silently.
    }
  }
}
