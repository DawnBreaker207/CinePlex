import { TestBed } from '@angular/core/testing';
import { TabAlertService } from './tab-alert.service';

describe('TabAlertService', () => {
  it('exposes stopAlert() cleanly and keeps original document title when tab is visible', () => {
    const originalTitle = document.title;
    TestBed.configureTestingModule({});
    const service = TestBed.inject(TabAlertService);
    service.alert('Seat expiring!');
    service.stopAlert();
    expect(document.title).toBe(originalTitle);
  });
});
