import { Directive, HostListener, input } from '@angular/core';

const DEFAULT_CINEMA_PLACEHOLDER =
  'data:image/svg+xml;charset=UTF-8,' +
  encodeURIComponent(
    `<svg width="400" height="600" viewBox="0 0 400 600" xmlns="http://www.w3.org/2000/svg">
      <rect width="400" height="600" fill="#161a20"/>
      <rect x="20" y="20" width="360" height="560" rx="16" fill="#0b0d10" stroke="rgba(255,255,255,0.08)" stroke-width="2"/>
      <circle cx="200" cy="270" r="48" fill="#e4002b" fill-opacity="0.15"/>
      <path d="M185 245 L225 270 L185 295 Z" fill="#e4002b"/>
      <text x="200" y="360" text-anchor="middle" fill="#a0aec0" font-family="sans-serif" font-size="14" font-weight="600" letter-spacing="1">CINEPLEX</text>
    </svg>`.trim(),
  );

/**
 * Image fallback directive with infinite loop protection.
 * Automatically displays a cinematic placeholder if image fails to load (404/network error).
 */
@Directive({
  // eslint-disable-next-line @angular-eslint/directive-selector
  selector: 'img[appImgFallback]',
  standalone: true,
})
export class ImgFallbackDirective {
  readonly appImgFallback = input<string>('');

  @HostListener('error', ['$event'])
  onError(event: Event): void {
    const el = event.target as HTMLImageElement;
    if (!el || el.dataset['fbApplied']) return;

    const fallback = this.appImgFallback() || DEFAULT_CINEMA_PLACEHOLDER;
    if (el.src === fallback) return;

    el.dataset['fbApplied'] = '1';
    el.src = fallback;
  }
}
