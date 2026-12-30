export type ReservationStatus = 'CONFIRMED' | 'CANCELED' | 'PENDING' | 'FAILED' | 'EXPIRED' | 'REFUNDED';

export type PaymentMethod = 'MOMO' | 'VNPAY' | 'ZALOPAY' | 'VIETQR' | 'CASH' | 'MOCK' | 'UNKNOWN';

export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELED' | 'REFUND_PENDING' | 'REFUNDED';

export type PermissionKey = 'CONTENT' | 'PRICING' | 'FINANCE' | 'ACCOUNTS';

export const PERMISSION_KEY_LABELS: Record<PermissionKey, string> = {
  CONTENT: 'permission.key.content',
  PRICING: 'permission.key.pricing',
  FINANCE: 'permission.key.finance',
  ACCOUNTS: 'permission.key.accounts',
};

export type SeatStatus = 'AVAILABLE' | 'BOOKED' | 'SELECTED' | 'HOLD';

export type Mode = 'add' | 'edit' | 'view';

export enum Role {
  USER = 'USER',
  STAFF = 'STAFF',
  MANAGER = 'MANAGER',
  ADMIN = 'ADMIN',
  OWNER = 'OWNER',
}

export const ADMIN_ENTRY_ROLES: readonly string[] = [
  Role.STAFF,
  Role.MANAGER,
  Role.ADMIN,
  Role.OWNER,
];

export const MANAGER_ROLES: readonly string[] = [
  Role.MANAGER,
  Role.ADMIN,
  Role.OWNER,
];

export const PRIVILEGED_ROLES: readonly string[] = [
  Role.ADMIN,
  Role.OWNER,
];
