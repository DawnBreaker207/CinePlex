import { TestBed } from '@angular/core/testing';
import { ToastService } from '@core/services/toast/toast.service';
import { GlobalErrorHandler } from './global-error.handler';

describe('GlobalErrorHandler', () => {
  it('handles standard Error objects without throwing', () => {
    const notifySpy = jasmine.createSpy('createNotification');
    TestBed.configureTestingModule({
      providers: [
        GlobalErrorHandler,
        { provide: ToastService, useValue: { createNotification: notifySpy } },
      ],
    });
    const handler = TestBed.inject(GlobalErrorHandler);
    expect(() => handler.handleError(new Error('Boom'))).not.toThrow();
  });
});
