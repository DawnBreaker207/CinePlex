import { SocketService } from './socket.service';
import { TestBed } from '@angular/core/testing';

import { testProviders } from '@shared/testing/test-providers';
import { AuthService } from '@core/auth/auth.service';
import { RxStompConfig } from '@stomp/rx-stomp';

describe('SocketService', () => {
  let service: SocketService;
  let accessToken: string | null;

  beforeEach(() => {
    accessToken = null;
    TestBed.configureTestingModule({
      providers: [
        testProviders,
        SocketService,
        { provide: AuthService, useValue: { accessToken: () => accessToken } },
      ],
    });
    service = TestBed.inject(SocketService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('adds the current access token to each STOMP connection', async () => {
    accessToken = 'access-token';
    spyOn(service, 'activate');
    let beforeConnect: RxStompConfig['beforeConnect'];
    spyOn(service, 'configure').and.callFake((config) => {
      beforeConnect = config.beforeConnect;
    });

    service.ensureConnected();
    await beforeConnect?.(service);

    expect(service.stompClient.connectHeaders).toEqual({
      Authorization: 'Bearer access-token',
    });
    expect(service.activate).toHaveBeenCalled();
  });
});
