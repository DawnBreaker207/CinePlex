export interface AuditDiffRow {
  key: string;
  labelKey: string;
  fallbackLabel: string;
  before: string;
  after: string;
}

const FIELD_LABELS: Record<string, string> = {
  status: 'Trạng thái',
  reservationStatus: 'Trạng thái đơn',
  paymentStatus: 'Trạng thái thanh toán',
  isActive: 'Hoạt động',
  is_active: 'Hoạt động',
  active: 'Hoạt động',
  price: 'Giá',
  vipPrice: 'Giá VIP',
  prices: 'Bảng giá',
  totalAmount: 'Tổng tiền',
  total_amount: 'Tổng tiền',
  amount: 'Số tiền',
  discountAmount: 'Số tiền giảm',
  discountValue: 'Giá trị giảm',
  discountType: 'Loại giảm giá',
  code: 'Mã',
  reservationCode: 'Mã đơn',
  title: 'Tiêu đề',
  name: 'Tên',
  username: 'Tên đăng nhập',
  email: 'Email',
  phone: 'Số điện thoại',
  role: 'Vai trò',
  roles: 'Vai trò',
  seatType: 'Loại ghế',
  seatNumber: 'Số ghế',
  showDate: 'Ngày chiếu',
  showTime: 'Giờ chiếu',
  startAt: 'Bắt đầu lúc',
  endAt: 'Kết thúc lúc',
  starts_at: 'Bắt đầu lúc',
  ends_at: 'Kết thúc lúc',
  quantityTotal: 'Tổng số lượng',
  quantityUsed: 'Đã sử dụng',
  maxPerUser: 'Giới hạn / tài khoản',
  duration: 'Thời lượng',
  ageRating: 'Giới hạn tuổi',
};

const HIDDEN_SUBSTRINGS = ['password', 'token', 'secret', 'signature', 'hash', 'totp'];
const ALLOWED_AT_KEYS = new Set(['startat', 'endat', 'starts_at', 'ends_at', 'starttime', 'endtime']);
const MONEY_KEY_RE = /price|amount|discount|payable|total/i;
const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}(T\d{2}:\d{2}(:\d{2})?(\.\d+)?(Z|[+-]\d{2}:?\d{2})?)?$/;

const vndFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
});

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isHiddenKey(key: string): boolean {
  const lower = key.toLowerCase();
  if (lower === 'id') return true;
  if (HIDDEN_SUBSTRINGS.some((s) => lower.includes(s))) return true;
  if ((lower.endsWith('_at') || lower.endsWith('at')) && !ALLOWED_AT_KEYS.has(lower)) {
    if (lower.endsWith('_at') || /createdat|updatedat|deletedat|revokedat/i.test(key)) return true;
  }
  return false;
}

function truncate(value: string, max = 80): string {
  return value.length > max ? `${value.slice(0, max)}…` : value;
}

function humanize(key: string): string {
  return key
    .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
    .split(/[_\s.]+/)
    .filter(Boolean)
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');
}

function toRecord(value: unknown): Record<string, unknown> {
  if (value == null || value === '') return {};
  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (!trimmed.startsWith('{') && !trimmed.startsWith('[')) return {};
    try {
      const parsed: unknown = JSON.parse(trimmed);
      return isPlainObject(parsed) ? parsed : {};
    } catch {
      return {};
    }
  }
  return isPlainObject(value) ? value : {};
}

function formatDateValue(raw: string): string {
  const d = new Date(raw);
  if (Number.isNaN(d.getTime())) return truncate(raw);
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(d);
}

function safeStringify(value: unknown): string {
  try {
    return JSON.stringify(value) ?? String(value);
  } catch {
    return '[unserializable]';
  }
}

function formatValue(key: string, value: unknown, parentKey?: string): string {
  if (value === undefined || value === null || value === '') return '—';
  if (typeof value === 'boolean') return value ? 'true' : 'false';
  if (typeof value === 'number') {
    const isMoney =
      MONEY_KEY_RE.test(key) || (parentKey !== undefined && MONEY_KEY_RE.test(parentKey));
    if (isMoney && Number.isFinite(value)) return vndFormatter.format(value);
    return String(value);
  }
  if (typeof value === 'string') {
    if (ISO_DATE_RE.test(value)) return formatDateValue(value);
    return truncate(value);
  }
  if (Array.isArray(value)) return `${value.length}`;
  if (isPlainObject(value)) {
    for (const refKey of ['name', 'code', 'title'] as const) {
      const refVal = value[refKey];
      if (typeof refVal === 'string' && refVal.trim()) return truncate(refVal);
    }
    return truncate(safeStringify(value));
  }
  return truncate(String(value));
}

function canonicalize(v: unknown): unknown {
  if (Array.isArray(v)) return v.map(canonicalize);
  if (isPlainObject(v)) {
    const out: Record<string, unknown> = {};
    for (const k of Object.keys(v).sort()) {
      out[k] = canonicalize(v[k]);
    }
    return out;
  }
  return v;
}

function canonicalEqual(a: unknown, b: unknown): boolean {
  try {
    return JSON.stringify(canonicalize(a)) === JSON.stringify(canonicalize(b));
  } catch {
    return a === b;
  }
}

export function buildAuditDiff(
  beforeRaw: unknown,
  afterRaw: unknown,
  fallbackBefore?: string | null,
  fallbackAfter?: string | null,
): AuditDiffRow[] {
  const before = toRecord(beforeRaw);
  const after = toRecord(afterRaw);
  const keys = Array.from(new Set([...Object.keys(before), ...Object.keys(after)]))
    .filter((k) => !isHiddenKey(k))
    .sort();

  const rows: AuditDiffRow[] = [];
  for (const key of keys) {
    const bVal = before[key];
    const aVal = after[key];
    if (canonicalEqual(bVal, aVal)) continue;

    if (isPlainObject(bVal) && isPlainObject(aVal)) {
      const subKeys = Array.from(new Set([...Object.keys(bVal), ...Object.keys(aVal)]))
        .filter((sk) => !isHiddenKey(sk))
        .sort();
      let pushedSub = false;
      for (const sk of subKeys) {
        if (canonicalEqual(bVal[sk], aVal[sk])) continue;
        rows.push({
          key: `${key}.${sk}`,
          labelKey: `admin.audit.field.${sk}`,
          fallbackLabel: `${FIELD_LABELS[key] ?? humanize(key)} · ${FIELD_LABELS[sk] ?? humanize(sk)}`,
          before: formatValue(sk, bVal[sk], key),
          after: formatValue(sk, aVal[sk], key),
        });
        pushedSub = true;
      }
      if (pushedSub) continue;
    }

    rows.push({
      key,
      labelKey: `admin.audit.field.${key}`,
      fallbackLabel: FIELD_LABELS[key] ?? humanize(key),
      before: formatValue(key, bVal),
      after: formatValue(key, aVal),
    });
  }

  if (rows.length === 0 && (fallbackBefore || fallbackAfter) && fallbackBefore !== fallbackAfter) {
    rows.push({
      key: 'state',
      labelKey: 'admin.audit.field.status',
      fallbackLabel: 'Trạng thái',
      before: fallbackBefore ?? '—',
      after: fallbackAfter ?? '—',
    });
  }

  return rows;
}
