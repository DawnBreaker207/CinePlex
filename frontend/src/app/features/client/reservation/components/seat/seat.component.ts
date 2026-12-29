import { Component, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { SeatIconComponent } from '@shared/components/seat/seat.component';
import { Seat } from '@domain/seat/models/seat.model';
import { SeatService } from '@domain/seat/data-access/seat.service';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { TranslatePipe } from '@ngx-translate/core';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';
import { finalize } from 'rxjs';

@Component({
  selector: 'app-seat',
  imports: [CommonModule, NzIconModule, SeatIconComponent, TranslatePipe],
  templateUrl: './seat.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SeatComponent {
  // Presentational — ReservationComponent owns seat-map init.
  readonly seatStore = inject(SeatStore);
  private readonly seatService = inject(SeatService);
  private readonly showtimeStore = inject(ShowtimeStore);

  readonly suggesting = signal(false);
  readonly suggestedLabel = signal<string | null>(null);

  applySuggestion(count: number): void {
    const showtimeId = this.showtimeStore.selectedShowtime()?.id;
    if (!showtimeId || this.suggesting()) return;
    this.suggesting.set(true);
    this.suggestedLabel.set(null);
    this.seatService
      .suggestSeats(showtimeId, count, 1)
      .pipe(finalize(() => this.suggesting.set(false)))
      .subscribe({
        next: (blocks) => {
          if (!blocks.length) {
            this.suggestedLabel.set('Không còn cụm ghế liền kề phù hợp');
            return;
          }
          const pick = blocks[0];
          const wanted = new Set(pick.seatIds);
          this.clearSelection();
          const targets = this.seatStore.seats().filter((s) => wanted.has(s.id));
          if (targets.length) {
            this.seatStore.toggleSeats(targets);
            this.suggestedLabel.set(
              pick.seatNumbers.join(', ') + (pick.leavesOrphanSeat ? ' (có ghế lẻ cạnh)' : ''),
            );
          }
        },
        error: () => this.suggestedLabel.set('Không tải được gợi ý ghế'),
      });
  }

  toggleCell(seats: Seat[]) {
    this.seatStore.toggleSeats(seats);
  }

  isCellDisabled(seats: Seat[]): boolean {
    return seats.some((s) => s.status === 'BOOKED' || s.status === 'HOLD');
  }

  getSeatClass(seat: Seat, span = 1): string {
    const base = 'transition-colors duration-150 ease-in-out';
    switch (seat.status) {
      case 'BOOKED':
        return `${base} text-neutral-300 dark:text-neutral-800 opacity-75 cursor-not-allowed`;
      case 'HOLD':
        return `${base} text-warning cursor-not-allowed`;
      case 'SELECTED':
        return `${base} text-primary cursor-pointer scale-105 drop-shadow-sm`;
      default:
        // Custom seat icon shape carries the seat type; tint matches legend 1:1.
        if (span > 1) {
          return `${base} text-purple-600 dark:text-purple-600 cursor-pointer hover:text-purple-700 dark:hover:text-purple-500`;
        }
        if (seat.seatType === 'VIP') {
          return `${base} text-amber-500 dark:text-amber-400 cursor-pointer hover:text-amber-600 dark:hover:text-amber-300`;
        }
        return `${base} text-neutral-600 dark:text-neutral-600 cursor-pointer hover:text-primary`;
    }
  }

  // Shape carries the type in every status: couple units render the
  // long bench, VIP seats the chair with crown, everything else single.
  iconVariant(cell: { span: number }, seat: Seat): 'single' | 'couple' | 'vip' {
    if (cell.span > 1) return 'couple';
    return seat.seatType === 'VIP' ? 'vip' : 'single';
  }

  readonly hasOrphanSeat = computed(() => {
    for (const row of this.seatStore.groupedSeats()) {
      const cells = row.cells;
      const hasSelectedInRow = cells.some((c) =>
        c.seats.some((s) => s.status === 'SELECTED'),
      );
      if (!hasSelectedInRow) continue;

      for (let i = 0; i < cells.length; i++) {
        const cell = cells[i];
        if (cell.seats.length !== 1 || cell.seats[0].status !== 'AVAILABLE') {
          continue;
        }
        const leftBlocked =
          i === 0 ||
          cells[i - 1].seats.length === 0 ||
          cells[i - 1].seats.some((s) => s.status !== 'AVAILABLE');
        const rightBlocked =
          i === cells.length - 1 ||
          cells[i + 1].seats.length === 0 ||
          cells[i + 1].seats.some((s) => s.status !== 'AVAILABLE');
        if (leftBlocked && rightBlocked) return true;
      }
    }
    return false;
  });

  get selectedSeatNames(): string {
    return this.seatStore.selectedSeats().map((s) => s.seatNumber).join(', ');
  }

  clearSelection(): void {
    const selected = [...this.seatStore.selectedSeats()];
    for (const seat of selected) {
      this.seatStore.toggleSeats([seat]);
    }
  }
}
