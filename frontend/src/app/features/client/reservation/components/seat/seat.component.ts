import { Component, computed, inject, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { SeatIconComponent } from '@shared/components/seat/seat.component';
import { Seat } from '@domain/seat/models/seat.model';
import { TranslatePipe } from '@ngx-translate/core';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';

@Component({
  selector: 'app-seat',
  imports: [CommonModule, NzIconModule, SeatIconComponent, TranslatePipe],
  templateUrl: './seat.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SeatComponent {
  // Presentational — ReservationComponent owns seat-map init.
  readonly seatStore = inject(SeatStore);

  toggleCell(seats: Seat[]) {
    this.seatStore.toggleSeats(seats);
  }

  isCellDisabled(seats: Seat[]): boolean {
    return seats.some((s) => s.status === 'BOOKED' || s.status === 'HOLD');
  }

  getSeatClass(seat: Seat): string {
    const base = 'transition-colors duration-200 ease-in-out';
    switch (seat.status) {
      case 'BOOKED':
        return `${base} text-neutral-300 dark:text-neutral-700 opacity-60 cursor-not-allowed`;
      case 'HOLD':
        return `${base} text-warning cursor-not-allowed`;
      case 'SELECTED':
        return `${base} text-primary cursor-pointer scale-110 drop-shadow-sm`;
      default:
        // Color carries status only; the icon shape carries the seat type.
        return `${base} text-muted cursor-pointer hover:text-success hover:scale-105`;
    }
  }

  // Shape carries the type in every status: couple units render the
  // long bench, VIP seats the full chair, everything else pinched single.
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

  selectBestSeats(count: number): void {
    const rows = this.seatStore.groupedSeats();
    if (rows.length === 0) return;

    const midRow = (rows.length - 1) / 2;
    let bestRun: Seat[] | null = null;
    let bestScore = Number.POSITIVE_INFINITY;

    for (let rowIdx = 0; rowIdx < rows.length; rowIdx++) {
      const cells = rows[rowIdx].cells;
      const midCol = (cells.length - 1) / 2;
      for (let i = 0; i <= cells.length - count; i++) {
        const run: Seat[] = [];
        let valid = true;
        for (let j = 0; j < count; j++) {
          const cell = cells[i + j];
          if (
            cell.seats.length !== 1 ||
            (cell.seats[0].status !== 'AVAILABLE' &&
              cell.seats[0].status !== 'SELECTED')
          ) {
            valid = false;
            break;
          }
          run.push(cell.seats[0]);
        }
        if (!valid) continue;
        const centerCol = i + (count - 1) / 2;
        const score = Math.abs(rowIdx - midRow) * 2 + Math.abs(centerCol - midCol);
        if (score < bestScore) {
          bestScore = score;
          bestRun = run;
        }
      }
    }

    if (!bestRun) return;
    this.clearSelection();
    for (const seat of bestRun) {
      this.seatStore.toggleSeats([seat]);
    }
  }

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
