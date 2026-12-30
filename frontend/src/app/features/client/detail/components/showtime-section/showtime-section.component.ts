import {
  ChangeDetectionStrategy,
  Component,
  inject,
  input,
  output,
} from '@angular/core';
import { DatePipe, NgClass } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthStore } from '@core/auth/auth.store';
import { ToastService } from '@core/services/ui/toast.service';
import { EngagementService } from '@domain/engagement/engagement.service';
import { errorMessage } from '@shared/utils/error.helper';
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
  private readonly authStore = inject(AuthStore);
  private readonly engagement = inject(EngagementService);
  private readonly toast = inject(ToastService);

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
    if (this.isPastShowtime(show.time)) return;
    if (show.availableSeats === 0) {
      if (!this.authStore.isAuthenticated()) {
        this.toast.createNotification({
          type: 'info',
          title: 'Suất chiếu đã hết vé',
          message: 'Đăng nhập để đăng ký danh sách chờ khi có ghế hủy.',
        });
        return;
      }
      this.engagement.joinWaitlist(show.id, 1).subscribe({
        next: () => {
          this.toast.createNotification({
            type: 'success',
            title: 'Đã đăng ký chờ vé',
            message: `Bạn sẽ được ghi nhận vào danh sách chờ suất ${show.time}. Xem tại Hồ sơ → Điểm thưởng & Chờ vé.`,
          });
        },
        error: (err) => {
          this.toast.createNotification({
            type: 'error',
            title: 'Không thể đăng ký chờ vé',
            message: errorMessage(err),
          });
        },
      });
      return;
    }
    this.showtimeSelect.emit({ showtimeId: show.id, theaterId: cinemaId });
  }
}
