import { Seat } from '@domain/seat/models/seat.model';
import { Showtime } from '@domain/showtime/models/showtime.model';
import { formatDate } from '@shared/utils/date.helper';
import { buildFixedRow, trimOuterEmptyCells } from '@shared/utils/seat-layout';

export interface PosDateOption {
  label: string;
  date: string;
}

export interface MovieShowtimeGroup {
  title: string;
  poster: string;
  showtimes: Showtime[];
}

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

export function buildPosDates(todayLabel: string, tomorrowLabel: string, days = 5): PosDateOption[] {
  const dates: PosDateOption[] = [];
  const today = new Date();
  const dayNames = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
  for (let i = 0; i < days; i++) {
    const d = new Date(today);
    d.setDate(today.getDate() + i);
    const iso = formatDate(d);
    const shortDate = `${d.getDate()}/${d.getMonth() + 1}`;
    let label = `${dayNames[d.getDay()]} (${shortDate})`;
    if (i === 0) label = `${todayLabel} (${shortDate})`;
    else if (i === 1) label = `${tomorrowLabel} (${shortDate})`;
    dates.push({ label, date: iso });
  }
  return dates;
}

export function groupCounterSeats(seats: readonly Seat[]) {
  const groups = seats.reduce(
    (acc, seat) => {
      const row = seat.seatNumber.charAt(0);
      acc[row] = acc[row] || [];
      acc[row].push(seat);
      return acc;
    },
    {} as Record<string, Seat[]>,
  );

  const sortRowLabels = (a: string, b: string) =>
    a.length === b.length ? a.localeCompare(b) : a.length - b.length;

  return Object.keys(groups)
    .sort(sortRowLabels)
    .map((row) => ({
      row,
      cells: trimOuterEmptyCells(
        buildFixedRow(
          groups[row].map((s) => ({
            seatNumber: parseInt(s.seatNumber.slice(1)),
            seatType: s.seatType ?? 'NORMAL',
            ref: s,
          })),
        ),
      ).map((cell) => ({
        ...cell,
        seats: cell.seats.map((c) => c.ref),
      })),
    }));
}

export function groupShowtimesByMovie(showtimes: readonly Showtime[]): MovieShowtimeGroup[] {
  const map = new Map<number, MovieShowtimeGroup>();
  for (const st of showtimes) {
    const movieId = st.movieId;
    if (!map.has(movieId)) {
      map.set(movieId, {
        title: st.movieTitle || 'Phim ' + movieId,
        poster: st.moviePosterUrl || '',
        showtimes: [],
      });
    }
    map.get(movieId)!.showtimes.push(st);
  }
  return Array.from(map.values());
}

export function counterSeatClass(seat: Seat, isSelected: boolean): string {
  const base = 'transition-all duration-200 ease-in-out cursor-pointer';
  if (seat.status === 'BOOKED') return 'text-danger/60 cursor-not-allowed opacity-50';
  if (seat.status === 'HOLD') return 'text-warning/80 cursor-not-allowed opacity-75';
  if (isSelected) return 'text-primary scale-110 drop-shadow-[0_0_8px_rgba(225,29,72,0.55)]';
  return `${base} text-muted hover:text-success hover:scale-105`;
}

export function formatCounterDate(isoDate: string | Date | undefined): string {
  if (!isoDate) return '--/--/----';
  const d = new Date(isoDate);
  return d.toLocaleDateString('vi-VN');
}
