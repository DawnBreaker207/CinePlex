import { TestBed } from '@angular/core/testing';
import { CrossTabSyncService } from './cross-tab-sync.service';

describe('CrossTabSyncService', () => {
  it('broadcasts messages without throwing even if BroadcastChannel is limited', () => {
    TestBed.configureTestingModule({});
    const service = TestBed.inject(CrossTabSyncService);
    expect(() => service.broadcast({ type: 'AUTH_LOGOUT' })).not.toThrow();
  });
});
