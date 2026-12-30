import { DOCUMENT } from '@angular/common';
import { inject, Injectable } from '@angular/core';

/**
 * Announces transient status updates to screen readers via a shared aria-live region.
 */
@Injectable({ providedIn: 'root' })
export class A11yAnnouncerService {
  private readonly doc = inject(DOCUMENT);
  private region: HTMLElement | null = null;

  announce(message: string, politeness: 'polite' | 'assertive' = 'polite'): void {
    if (!message || typeof this.doc?.createElement !== 'function') {
      return;
    }
    const el = this.ensureRegion();
    el.setAttribute('aria-live', politeness);
    el.textContent = '';
    setTimeout(() => {
      el.textContent = message;
    }, 30);
  }

  private ensureRegion(): HTMLElement {
    if (this.region) return this.region;
    const el = this.doc.createElement('div');
    el.setAttribute('role', 'status');
    el.setAttribute('aria-atomic', 'true');
    el.className = 'sr-only';
    this.doc.body.appendChild(el);
    this.region = el;
    return el;
  }
}
