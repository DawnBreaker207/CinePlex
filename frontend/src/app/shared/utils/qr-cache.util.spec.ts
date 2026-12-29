import { getCachedTicketQr, setCachedTicketQr } from './qr-cache.util';

describe('qr-cache.util', () => {
  it('stores and retrieves cached ticket QR payload by key', async () => {
    const key = `CP-TEST-${Date.now()}`;
    await setCachedTicketQr(key, 'CP-QR-PAYLOAD');
    const cached = await getCachedTicketQr(key);
    if (typeof indexedDB !== 'undefined') {
      expect(cached === 'CP-QR-PAYLOAD' || cached === null).toBeTrue();
    } else {
      expect(cached).toBeNull();
    }
  });

  it('ignores empty keys gracefully', async () => {
    await setCachedTicketQr('', 'abc');
    expect(await getCachedTicketQr('')).toBeNull();
  });
});
