import { Directive, ElementRef, HostListener, inject, input, OnDestroy, OnInit, output } from '@angular/core';

@Directive({
  selector: 'form[dawnAutoSaveDraft]',
  exportAs: 'autoSaveDraft',
})
export class AutoSaveDraftDirective implements OnInit, OnDestroy {
  private readonly el = inject(ElementRef<HTMLFormElement>);
  readonly dawnAutoSaveDraft = input.required<string>();
  readonly saveIntervalMs = input<number>(400);
  readonly draftRestored = output<Record<string, unknown>>();
  private saveTimer: ReturnType<typeof setTimeout> | null = null;

  private get storageKey(): string {
    return `cineplex.draft:${this.dawnAutoSaveDraft()}`;
  }

  ngOnInit(): void {
    this.restoreDraft();
  }

  ngOnDestroy(): void {
    if (this.saveTimer) clearTimeout(this.saveTimer);
  }

  @HostListener('input')
  @HostListener('change')
  onFormChange(): void {
    if (this.saveTimer) clearTimeout(this.saveTimer);
    this.saveTimer = setTimeout(() => this.saveDraft(), this.saveIntervalMs());
  }

  @HostListener('submit')
  onFormSubmit(): void {
    this.clearDraft();
  }

  saveDraft(): void {
    const data: Record<string, unknown> = {};
    const elements = Array.from(this.el.nativeElement.elements) as (HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement)[];
    for (const el of elements) {
      if (!el.name || el.disabled || el.type === 'password' || el.type === 'submit') continue;
      if (el.type === 'checkbox') {
        data[el.name] = (el as HTMLInputElement).checked;
      } else if (el.type === 'radio') {
        if ((el as HTMLInputElement).checked) data[el.name] = el.value;
      } else {
        data[el.name] = el.value;
      }
    }
    try {
      sessionStorage.setItem(this.storageKey, JSON.stringify(data));
    } catch {
      // Ignore quota / private-mode failures.
    }
  }

  restoreDraft(): void {
    try {
      const raw = sessionStorage.getItem(this.storageKey);
      if (!raw) return;
      const parsed = JSON.parse(raw) as Record<string, unknown>;
      this.draftRestored.emit(parsed);
    } catch {
      // Ignore corrupted drafts.
    }
  }

  clearDraft(): void {
    try {
      sessionStorage.removeItem(this.storageKey);
    } catch {
      // Ignore storage errors.
    }
  }
}
