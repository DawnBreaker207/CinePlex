import { Seat } from '@domain/seat/models/seat.model';

export function groupSeatsByRowNatural(seats: Seat[]): Array<{ row: string; seats: Seat[] }> {
  const groups: Record<string, Seat[]> = {};
  for (const seat of seats) {
    const row = seat.seatNumber.charAt(0);
    if (!groups[row]) groups[row] = [];
    groups[row].push(seat);
  }
  const sortRowLabels = (a: string, b: string) =>
    a.length === b.length ? a.localeCompare(b) : a.length - b.length;

  return Object.keys(groups)
    .sort(sortRowLabels)
    .map((row) => ({
      row,
      seats: [...groups[row]].sort(
        (a, b) => parseInt(a.seatNumber.slice(1), 10) - parseInt(b.seatNumber.slice(1), 10),
      ),
    }));
}

export function calculatePosTotal(
  selected: Seat[],
  basePrice: number,
  vipPrice: number,
): number {
  return selected.reduce((sum, seat) => {
    if (typeof seat.price === 'number' && seat.price > 0) return sum + seat.price;
    if (seat.seatType === 'VIP') return sum + vipPrice;
    if (seat.seatType === 'DOUBLE' || seat.seatType === 'COUPLE') return sum + basePrice * 2;
    return sum + basePrice;
  }, 0);
}
