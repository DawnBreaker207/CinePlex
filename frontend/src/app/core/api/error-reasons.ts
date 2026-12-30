/**
 * Mirror of core backend ErrorCode.reason() values (lower_snake_case)
 * for type-safe switching and i18n mapping on the frontend.
 */
export const ERROR_REASONS = {
  MOVIE_NOT_FOUND: 'movie_not_found',
  RESERVATION_NOT_FOUND: 'reservation_not_found',
  RESERVATION_EXPIRED: 'reservation_expired',
  RESERVATION_PAST_SHOWTIME: 'reservation_past_showtime',
  RESERVATION_ALREADY_CHECKED_IN: 'reservation_already_checked_in',
  RESERVATION_ALREADY_COLLECTED: 'reservation_already_collected',
  SEAT_HELD_BY_ANOTHER: 'seat_held_by_another',
  SEAT_UNAVAILABLE: 'seat_unavailable',
  VOUCHER_NOT_FOUND: 'voucher_not_found',
  VOUCHER_EXPIRED: 'voucher_expired',
  VOUCHER_OUT_OF_STOCK: 'voucher_out_of_stock',
  VOUCHER_MAX_PER_USER: 'voucher_max_per_user',
  MIN_ORDER_NOT_MET: 'min_order_not_met',
  COMBO_NOT_FOUND: 'combo_not_found',
  COMBO_ORDER_NOT_FOUND: 'combo_order_not_found',
  COMBO_ORDER_ALREADY_COLLECTED: 'combo_order_already_collected',
  CAMPAIGN_NOT_FOUND: 'campaign_not_found',
  CAMPAIGN_INVALID_WINDOW: 'campaign_invalid_window',
  PRICING_RULE_NOT_FOUND: 'pricing_rule_not_found',
  INVALID_PRICE_CONFIG: 'invalid_price_config',
  PASSWORD_NOT_MATCH: 'password_not_match',
  PASSWORD_TOO_SHORT: 'password_too_short',
  PERMISSION_FORBIDDEN: 'permission_forbidden',
  INVALID_STATE_TRANSITION: 'invalid_state_transition',
  MFA_REQUIRED: 'mfa_required',
  MFA_INVALID_CODE: 'mfa_invalid_code',
  CONFLICT_DUPLICATE_REQUEST: 'conflict_duplicate_request',
} as const;

export type ErrorReason = (typeof ERROR_REASONS)[keyof typeof ERROR_REASONS];
