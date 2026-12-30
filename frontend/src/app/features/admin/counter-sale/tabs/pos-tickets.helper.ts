import {
  ComboItemDto,
  CounterSaleRequest,
} from '@domain/reservation/data-access/reservation.service';
import { Reservation } from '@domain/reservation/models/reservation.model';
import { Seat } from '@domain/seat/models/seat.model';
import { Showtime } from '@domain/showtime/models/showtime.model';
import { formatDate } from '@shared/utils/date.helper';
import { calculatePosTotal } from '../counter-sale.helpers';

export interface CounterSalePayloadInput {
  showtimeId: number;
  selectedSeats: Seat[];
  paymentMethod: string;
  customerName: string;
  customerPhone: string;
  voucherCode: string;
  combos: { comboId: number; quantity: number }[];
  fallbackCustomerName: string;
}

export function buildCounterSalePayload(input: CounterSalePayloadInput): CounterSaleRequest {
  const trimmedVoucher = input.voucherCode.trim().toUpperCase();
  return {
    showtimeId: input.showtimeId,
    seatIds: input.selectedSeats.map((s) => s.id),
    paymentMethod: input.paymentMethod,
    customerName: input.customerName.trim() || input.fallbackCustomerName,
    customerPhone: input.customerPhone.trim() || undefined,
    voucherCode: trimmedVoucher || undefined,
    comboItems:
      input.combos.length > 0
        ? input.combos.map((i) => ({ comboId: i.comboId, quantity: i.quantity }))
        : undefined,
  };
}

export function formatCounterSaleResult(reservation: Reservation) {
  const comboLines =
    reservation.comboOrder?.items.map((i) => `${i.name} × ${i.quantity}`) ?? [];
  const combinedTotal =
    (reservation.totalAmount ?? 0) +
    (reservation.comboOrder?.totalAmount ?? reservation.comboAmount ?? 0);
  const discountNote =
    reservation.discountAmount && reservation.discountAmount > 0
      ? ` (đã giảm ${reservation.discountAmount.toLocaleString('vi-VN')} đ)`
      : '';
  return { comboLines, combinedTotal, discountNote };
}

export function togglePosSeatSelection(
  currentSelected: Seat[],
  seat: Seat,
  maxSeats = 8,
): { next?: Seat[]; maxExceeded?: boolean } {
  if (seat.status === 'BOOKED' || seat.status === 'HOLD') {
    return {};
  }
  const exists = currentSelected.some((s) => s.id === seat.id);
  if (exists) {
    return { next: currentSelected.filter((s) => s.id !== seat.id) };
  }
  if (currentSelected.length >= maxSeats) {
    return { maxExceeded: true };
  }
  return { next: [...currentSelected, seat] };
}

export function getSeatIconVariant(cell: { span: number }, seat: Seat): 'single' | 'couple' | 'vip' {
  if (cell.span > 1) return 'couple';
  return seat.seatType === 'VIP' ? 'vip' : 'single';
}

export function buildSelectedCombos(combos: ComboItemDto[], qtyMap: Record<number, number>) {
  return combos
    .map((c) => {
      const quantity = qtyMap[c.id] ?? 0;
      return { comboId: c.id, name: c.name, quantity, subtotal: c.price * quantity };
    })
    .filter((i) => i.quantity > 0);
}

export function filterShowtimesByDate(showtimes: Showtime[], dateStr: string): Showtime[] {
  return showtimes.filter((st) => st.showDate && formatDate(new Date(st.showDate)) === dateStr);
}

export function validateCounterSale(
  st: Showtime | null,
  selected: Seat[],
  paymentMethod: string,
  cashGiven: number,
  totalPrice: number,
): { titleKey: string; msgKey: string } | null {
  if (!st || selected.length === 0) {
    return { titleKey: 'pos.warnIncompleteTitle', msgKey: 'pos.warnIncompleteMsg' };
  }
  if (paymentMethod === 'CASH' && cashGiven > 0 && cashGiven < totalPrice) {
    return { titleKey: 'pos.warnCashShortTitle', msgKey: 'pos.warnCashShortMsg' };
  }
  return null;
}

export function computePosTicketTotal(st: Showtime | null, selectedSeats: Seat[]): number {
  if (!st) return 0;
  const basePrice = st.price ?? 0;
  return calculatePosTotal(selectedSeats, basePrice, st.vipPrice ?? basePrice);
}

export function formatSuccessToastMsg(
  prefix: string,
  code: string,
  hasCombos: boolean,
  discountNote: string,
): string {
  return `${prefix}: ${code}${hasCombos ? ' (+ Combo)' : ''}${discountNote}`;
}

export function nextComboQtyMap(
  current: Record<number, number>,
  comboId: number,
  delta: number,
): Record<number, number> {
  return { ...current, [comboId]: Math.max(0, Math.min(20, (current[comboId] ?? 0) + delta)) };
}
