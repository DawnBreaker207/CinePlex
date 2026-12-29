import { FormControl, FormGroup } from '@angular/forms';
import { TestBed } from '@angular/core/testing';
import { FormDraftService } from './form-draft.service';

describe('FormDraftService', () => {
  let service: FormDraftService;
  const key = 'test_draft_key';

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(FormDraftService);
    localStorage.removeItem(`cineplex_draft:${key}`);
  });

  afterEach(() => {
    localStorage.removeItem(`cineplex_draft:${key}`);
  });

  it('restores and clears saved drafts', () => {
    localStorage.setItem(`cineplex_draft:${key}`, JSON.stringify({ title: 'Hello' }));
    expect(service.restore<{ title: string }>(key)).toEqual({ title: 'Hello' });
    service.clear(key);
    expect(service.restore(key)).toBeNull();
  });

  it('handles corrupted JSON gracefully', () => {
    localStorage.setItem(`cineplex_draft:${key}`, '{bad json');
    expect(service.restore(key)).toBeNull();
  });

  it('exposes watch() for FormGroup instances without throwing', () => {
    const form = new FormGroup({ name: new FormControl('') });
    expect(() => service.watch(key, form)).not.toThrow();
  });
});
