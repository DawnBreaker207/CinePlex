import { RxStompConfig } from '@stomp/rx-stomp';
import SockJS from 'sockjs-client';
import { getWsUrl } from '@core/config/runtime-config';

export const SocketConfig: RxStompConfig = {
  brokerURL: '',
  webSocketFactory: () => new SockJS(getWsUrl()),

  reconnectDelay: 5000,
  heartbeatIncoming: 0,
  heartbeatOutgoing: 20000,

  debug: () => {},

  connectHeaders: {},

  beforeConnect: () => {},
};
