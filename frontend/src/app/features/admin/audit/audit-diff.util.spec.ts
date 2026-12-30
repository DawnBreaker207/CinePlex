import { buildAuditDiff } from './audit-diff.util';

describe('buildAuditDiff', () => {
  it('hides secrets, tokens, hashes, ids and technical timestamps', () => {
    const rows = buildAuditDiff(
      JSON.stringify({ id: 1, passwordHash: 'a', refreshToken: 't1', secretKey: 's1', createdAt: '2026-01-01T00:00:00Z', price: 90000 }),
      JSON.stringify({ id: 2, passwordHash: 'b', refreshToken: 't2', secretKey: 's2', createdAt: '2026-01-02T00:00:00Z', price: 110000 }),
    );
    expect(rows.length).toBe(1);
    expect(rows[0].key).toBe('price');
    expect(rows[0].before).toContain('90.000');
    expect(rows[0].after).toContain('110.000');
  });

  it('collapses reference objects to name/code/title', () => {
    const rows = buildAuditDiff(
      { theater: { id: 1, name: 'Cầu Giấy' } },
      { theater: { id: 2, name: 'Thanh Xuân' } },
    );
    expect(rows.length).toBe(1);
    expect(rows[0].before).toBe('Cầu Giấy');
    expect(rows[0].after).toBe('Thanh Xuân');
  });

  it('ignores object key ordering differences', () => {
    const rows = buildAuditDiff(
      { meta: { a: 1, b: 2 } },
      { meta: { b: 2, a: 1 } },
    );
    expect(rows.length).toBe(0);
  });

  it('falls back to fromState / toState when JSON payloads are empty', () => {
    const rows = buildAuditDiff(null, null, 'PENDING', 'CONFIRMED');
    expect(rows.length).toBe(1);
    expect(rows[0].before).toBe('PENDING');
    expect(rows[0].after).toBe('CONFIRMED');
  });

  it('tolerates malformed JSON strings without throwing', () => {
    const rows = buildAuditDiff('{bad json', 'also-bad', 'A', 'B');
    expect(rows.length).toBe(1);
    expect(rows[0].before).toBe('A');
    expect(rows[0].after).toBe('B');
  });
});
