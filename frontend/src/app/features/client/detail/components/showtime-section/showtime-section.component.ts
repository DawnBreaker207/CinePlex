import {
  ChangeDetectionStrategy,
  Component,
  input,
  output,
} from '@angular/core';
import { DatePipe, NgClass } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { TranslatePipe } from '@ngx-translate/core';
import dayjs from 'dayjs';

export interface CinemaShowtime {
  id: number;
  time: string;
  roomName?: string;
  availableSeats: number;
  totalSeats: number;
}

export interface CinemaGroup {
  id: number;
  name: string;
  showtimes: CinemaShowtime[];
}

@Component({
  selector: 'app-showtime-section',
  imports: [DatePipe, NgClass, NzButtonModule, NzIconModule, TranslatePipe],
  templateUrl: './showtime-section.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ShowtimeSectionComponent {
  readonly dates = input.required<Date[]>();
  readonly selectedDate = input.required<Date>();
  readonly cinemas = input.required<CinemaGroup[]>();
  readonly dateChange = output<Date>();
  readonly showtimeSelect = output<{ showtimeId: number; theaterId: number }>();

  selectDate(date: Date) {
    this.dateChange.emit(date);
  }

  isPastShowtime(time: string): boolean {
    const dateStr = dayjs(this.selectedDate()).format('YYYY-MM-DD');
    const cleanTime = time.length === 5 ? `${time}:00` : time;
    const dt = dayjs(`${dateStr}T${cleanTime}`);
    return dt.isValid() && dt.isBefore(dayjs());
  }

  selectShowtime(cinemaId: number, show: CinemaShowtime) {
    if (show.availableSeats === 0 || this.isPastShowtime(show.time)) return;
    this.showtimeSelect.emit({ showtimeId: show.id, theaterId: cinemaId });
  }
}
