import { PaymentMethod } from '@core/constants/enum';
import {
  Reservation,
  ReservationRequest,
} from '@domain/reservation/models/reservation.model';

export interface ReservationState {
  reservation: Reservation | null;
  reservationId: string | null;
  userId: number | null;
  loading: boolean;
  currentTTL: {
    reservationId: string;
    ttl: number;
    expiredAt: Date;
  } | null;
  saving: boolean;
  error: string | null;
  holdingSeats: boolean;
  submittingPayment: boolean;
  paymentError: string | null;
  onCheckoutStep: boolean;
  onPaymentStep: boolean;
  expiredAtCheckout: boolean;
}

export const initialState: ReservationState = {
  reservation: null,
  reservationId: null,
  userId: null,
  currentTTL: null,
  loading: false,
  saving: false,
  error: null,
  holdingSeats: false,
  submittingPayment: false,
  paymentError: null,
  onCheckoutStep: false,
  onPaymentStep: false,
  expiredAtCheckout: false,
};

export function toPaymentMethod(value: string): PaymentMethod {
  switch (value) {
    case 'vietqr':
      return 'VIETQR';
    case 'momo':
      return 'MOMO';
    case 'zalopay':
      return 'ZALOPAY';
    case 'cash':
      return 'CASH';
    case 'mock':
      return 'MOCK';
    case 'atm':
    case 'visa':
    case 'vnpay':
      return 'VNPAY';
    default:
      return 'VNPAY';
  }
}

export function formatCountdownTTL(ttl: number | undefined): string {
  if (!ttl) return '00:00';
  const m = Math.floor(ttl / 60);
  const s = ttl % 60;
  return `${m}:${s.toString().padStart(2, '0')}`;
}

export function buildHoldPayload(
  reservationId: string | null,
  userId: number | undefined,
  showtimeId: number | undefined,
  seatIds: number[],
): ReservationRequest | null {
  if (!reservationId || !userId || !showtimeId || seatIds.length === 0) {
    return null;
  }
  return { reservationId, userId, showtimeId, seatIds };
}
