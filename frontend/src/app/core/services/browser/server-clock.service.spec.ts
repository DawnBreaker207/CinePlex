import { TestBed } from '@angular/core/testing';
import { ServerClockService } from './server-clock.service';

describe('ServerClockService', () => {
  let service: ServerClockService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(ServerClockService);
  });

  afterEach(() => {
    service.ngOnDestroy();
  });

  it('calibrates offset using median of recent server samples', () => {
    const baseNow = Date.now();
    service.sample(baseNow + 5000);
    service.sample(baseNow + 5200);
    service.sample(baseNow + 60000); // outlier
    const delta = service.now() - baseNow;
    expect(delta).toBeGreaterThanOrEqual(4500);
    expect(delta).toBeLessThanOrEqual(6500);
  });

  it('clamps remainingMs at zero for past timestamps', () => {
    expect(service.remainingMs(Date.now() - 10_000)).toBe(0);
    expect(service.remainingMs('invalid-date')).toBe(0);
  });
});
