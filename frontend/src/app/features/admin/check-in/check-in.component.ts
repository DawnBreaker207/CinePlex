import {
  Component,
  ChangeDetectionStrategy,
  inject,
  signal,
  viewChild,
  ElementRef,
  OnDestroy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzResultModule } from 'ng-zorro-antd/result';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ToastService } from '@core/services/ui/toast.service';
import { WakeLockService } from '@core/services/browser/wake-lock.service';
import { formatClockTime } from '@shared/utils/date.helper';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { Reservation } from '@domain/reservation/models/reservation.model';
import { TicketStubComponent } from '@shared/components/ticket-stub/ticket-stub.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { CheckInScannerService } from './check-in-scanner.service';
import {
  buildCheckInTicketMeta,
  CheckinWindowBadge,
  computeCheckinWindow,
} from './check-in.helpers';

@Component({
  selector: 'app-check-in',
  imports: [
    CommonModule,
    FormsModule,
    NzButtonModule,
    NzInputModule,
    NzIconModule,
    NzTagModule,
    NzResultModule,
    NzSpinModule,
    TranslatePipe,
    CurrencyFormatPipe,
    TicketStubComponent,
  ],
  providers: [CheckInScannerService],
  templateUrl: './check-in.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CheckInComponent implements OnDestroy {
  private readonly reservationService = inject(ReservationService);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(ToastService);
  private readonly wakeLock = inject(WakeLockService);
  private readonly scanner = inject(CheckInScannerService);

  readonly videoElement = viewChild<ElementRef<HTMLVideoElement>>('videoElement');

  code = '';
  loading = signal(false);
  error = signal<string | null>(null);
  reservation = signal<Reservation | null>(null);
  checkedIn = signal(false);
  cameraOpen = signal(false);
  cameraError = signal<string | null>(null);

  formatTime = formatClockTime;

  ngOnDestroy(): void {
    this.scanner.dispose(this.videoElement()?.nativeElement);
    void this.wakeLock.release();
  }

  toggleCamera(): void {
    const willOpen = !this.cameraOpen();
    this.cameraOpen.set(willOpen);
    if (willOpen) {
      void this.wakeLock.acquire();
      setTimeout(() => void this.startCamera(), 100);
    } else {
      this.scanner.stopCamera(this.videoElement()?.nativeElement);
      void this.wakeLock.release();
    }
  }

  async startCamera(): Promise<void> {
    this.cameraError.set(null);
    const err = await this.scanner.startCamera(
      this.videoElement()?.nativeElement,
      (detectedCode) => {
        this.code = detectedCode;
        this.scanner.stopCamera(this.videoElement()?.nativeElement);
        this.cameraOpen.set(false);
        this.search();
      },
      this.translate.instant('checkin.cameraDenied'),
      this.translate.instant('checkin.cameraUnsupported'),
    );
    if (err) {
      this.cameraError.set(err);
    }
  }

  search(): void {
    const id = this.code.trim();
    if (!id) return;
    this.loading.set(true);
    this.error.set(null);
    this.reservationService.getReservation(id).subscribe({
      next: (res) => {
        this.reservation.set(res);
        this.checkedIn.set(res.checkedIn === true);
        this.loading.set(false);
      },
      error: () => {
        this.scanner.playScanBeep('error');
        this.error.set(this.translate.instant('checkin.notFound'));
        this.loading.set(false);
      },
    });
  }

  confirm(): void {
    const res = this.reservation();
    if (!res || this.loading()) return;
    this.loading.set(true);
    this.error.set(null);
    this.reservationService.checkIn(res.reservationCode || this.code.trim()).subscribe({
      next: (updated) => {
        this.scanner.playScanBeep('success');
        this.reservation.set(updated);
        this.checkedIn.set(updated.checkedIn ?? true);
        this.loading.set(false);
        this.toast.createNotification({
          type: 'success',
          title: this.translate.instant('checkin.done'),
          message: this.translate.instant('checkin.doneSub'),
        });
      },
      error: (err) => {
        this.scanner.playScanBeep('error');
        this.error.set(
          typeof err?.message === 'string' && err.message
            ? err.message
            : this.translate.instant('checkin.notFound'),
        );
        this.loading.set(false);
      },
    });
  }

  isCheckedIn(): boolean {
    return this.checkedIn();
  }

  ticketMeta(res: Reservation) {
    return buildCheckInTicketMeta(res, this.translate);
  }

  checkinWindowStatus(res: Reservation): CheckinWindowBadge {
    return computeCheckinWindow(res, this.translate);
  }
}
