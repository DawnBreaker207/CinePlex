import { TestBed } from '@angular/core/testing';
import { convertToParamMap } from '@angular/router';
import { of } from 'rxjs';
import { SafeStorageService } from '@core/services/browser/safe-storage.service';
import { parseListQueryParams } from '@shared/utils/typed-query-params';
import { filterNil } from '@shared/utils/rxjs-operators';
import { TimeAgoPipe } from '@shared/pipes/time-ago.pipe';
import { formatClockTime } from '@shared/utils/date.helper';

describe('Core FE patterns', () => {
  it('SafeStorageService stores and retrieves JSON safely', () => {
    TestBed.configureTestingModule({});
    const storage = TestBed.inject(SafeStorageService);
    storage.setJson('test_key', { count: 42 }, 'session');
    expect(storage.getJson<{ count: number } | null>('test_key', null, 'session')).toEqual({ count: 42 });
    storage.remove('test_key', 'session');
    expect(storage.getJson<{ count: number } | null>('test_key', null, 'session')).toBeNull();
  });

  it('parseListQueryParams clamps page >= 0 and size <= 100', () => {
    const parsed = parseListQueryParams(convertToParamMap({ page: '-5', size: '500', q: '  hello  ' }));
    expect(parsed.page).toBe(0);
    expect(parsed.size).toBe(100);
    expect(parsed.q).toBe('hello');
  });

  it('filterNil removes null and undefined values', (done) => {
    const out: number[] = [];
    of(1, null, 2, undefined, 3).pipe(filterNil()).subscribe({
      next: (v) => out.push(v),
      complete: () => {
        expect(out).toEqual([1, 2, 3]);
        done();
      },
    });
  });

  it('TimeAgoPipe formats recent timestamps in Vietnamese', () => {
    const pipe = new TimeAgoPipe();
    const now = new Date();
    expect(pipe.transform(now)).toBe('Vừa xong');
    expect(pipe.transform(new Date(now.getTime() - 5 * 60_000))).toContain('phút trước');
  });

  it('formatClockTime handles HH:mm:ss, ISO timestamps, and empty input', () => {
    expect(formatClockTime('19:30:00')).toBe('19:30');
    expect(formatClockTime(null)).toBe('--:--');
    expect(formatClockTime('invalid-date')).toBe('--:--');
  });
});
