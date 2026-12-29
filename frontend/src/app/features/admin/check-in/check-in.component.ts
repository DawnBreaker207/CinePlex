import {
  Component,
  ChangeDetectionStrategy,
  inject,
  signal,
  viewChild,
  ElementRef,
  AfterViewInit,
  OnDestroy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzTableModule } from 'ng-zorro-antd/table';
import { LucideAngularModule } from 'lucide-angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ToastService } from '@core/services/ui/toast.service';
import { WakeLockService } from '@core/services/browser/wake-lock.service';
import { formatClockTime } from '@shared/utils/date.helper';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { Reservation } from '@domain/reservation/models/reservation.model';
import { TicketPrintSlipComponent } from '@shared/components/ticket-print-slip/ticket-print-slip.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { CheckInScannerService } from './check-in-scanner.service';
import {
  CheckinWindowBadge,
  computeCheckinWindow,
} from './check-in.helpers';

const AUTO_CHECKIN_KEY = 'cineplex.checkin.autoConfirm';
const MAX_RECENT_SCANS = 10;

export type ScanOutcome = 'checked_in' | 'ready' | 'duplicate' | 'blocked' | 'not_found';

export interface RecentScanEntry {
  id: string;
  scannedAt: Date;
  code: string;
  movieTitle: string;
  seats: string;
  outcome: ScanOutcome;
  note?: string;
}

@Component({
  selector: 'app-check-in',
  imports: [
    CommonModule,
    FormsModule,
    NzButtonModule,
    NzInputModule,
    NzSwitchModule,
    NzTagModule,
    NzTableModule,
    LucideAngularModule,
    TranslatePipe,
    CurrencyFormatPipe,
    TicketPrintSlipComponent,
  ],
  providers: [CheckInScannerService],
  templateUrl: './check-in.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:keydown.escape)': 'resetScanner()',
  },
})
export class CheckInComponent implements AfterViewInit, OnDestroy {
  private readonly reservationService = inject(ReservationService);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(ToastService);
  private readonly wakeLock = inject(WakeLockService);
  private readonly scanner = inject(CheckInScannerService);

  readonly videoElement = viewChild<ElementRef<HTMLVideoElement>>('videoElement');
  readonly codeInput = viewChild<ElementRef<HTMLInputElement>>('codeInput');

  code = '';
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly reservation = signal<Reservation | null>(null);
  readonly checkedIn = signal(false);
  readonly duplicateScan = signal(false);
  readonly cameraOpen = signal(false);
  readonly cameraError = signal<string | null>(null);
  readonly recentScans = signal<RecentScanEntry[]>([]);
  readonly autoConfirm = signal(
    typeof localStorage !== 'undefined' && localStorage.getItem(AUTO_CHECKIN_KEY) === '1',
  );

  formatTime = formatClockTime;

  ngAfterViewInit(): void {
    this.focusInput();
  }

  ngOnDestroy(): void {
    this.scanner.dispose(this.videoElement()?.nativeElement);
    void this.wakeLock.release();
  }

  toggleAutoConfirm(enabled: boolean): void {
    this.autoConfirm.set(enabled);
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(AUTO_CHECKIN_KEY, enabled ? '1' : '0');
    }
    this.focusInput();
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
    if (err) this.cameraError.set(err);
  }

  statusBlocker(res: Reservation): { title: string; detail: string } | null {
    const st = res.reservationStatus;
    if (st === 'CANCELED') return { title: 'Vé đã bị hủy', detail: 'Không cho khách vào rạp. Hướng dẫn liên hệ quầy vé.' };
    if (st === 'REFUNDED') return { title: 'Vé đã hoàn tiền', detail: 'Đơn đặt đã hoàn tiền và không còn hiệu lực.' };
    if (st === 'EXPIRED') return { title: 'Vé đã hết hạn', detail: 'Phiên giữ ghế đã hết hạn thanh toán.' };
    if (st === 'PENDING' || st === 'FAILED') {
      return { title: 'Vé chưa thanh toán', detail: 'Vui lòng mời khách thanh toán tại quầy trước khi vào cổng.' };
    }
    return null;
  }

  search(): void {
    const id = this.code.trim();
    if (!id) return;
    this.loading.set(true);
    this.error.set(null);
    this.duplicateScan.set(false);
    this.reservationService.getReservation(id).subscribe({
      next: (res) => {
        this.reservation.set(res);
        const alreadyChecked = res.checkedIn === true;
        this.checkedIn.set(alreadyChecked);
        this.loading.set(false);

        const blocker = this.statusBlocker(res);
        if (alreadyChecked) {
          this.duplicateScan.set(true);
          this.scanner.playScanBeep('error');
          this.pushHistory(res, 'duplicate', 'Đã soát trước đó');
          return;
        }
        if (blocker) {
          this.scanner.playScanBeep('error');
          this.pushHistory(res, 'blocked', blocker.title);
          return;
        }

        const win = this.checkinWindowStatus(res);
        if (this.autoConfirm() && win.status === 'VALID') {
          this.confirm();
        } else {
          this.scanner.playScanBeep('scan');
          this.pushHistory(res, 'ready', win.text);
        }
      },
      error: () => {
        this.scanner.playScanBeep('error');
        this.reservation.set(null);
        this.error.set(this.translate.instant('checkin.notFound'));
        this.loading.set(false);
        this.pushNotFoundHistory(id);
        this.focusInput();
      },
    });
  }

  confirm(): void {
    const res = this.reservation();
    if (!res || this.loading() || this.statusBlocker(res) || this.checkedIn()) return;
    this.loading.set(true);
    this.error.set(null);
    this.reservationService.checkIn(res.reservationCode || this.code.trim()).subscribe({
      next: (updated) => {
        this.scanner.playScanBeep('success');
        this.reservation.set(updated);
        this.checkedIn.set(updated.checkedIn ?? true);
        this.duplicateScan.set(false);
        this.loading.set(false);
        this.pushHistory(updated, 'checked_in');
        this.toast.createNotification({
          type: 'success',
          title: this.translate.instant('checkin.done'),
          message: this.translate.instant('checkin.doneSub'),
        });
        this.focusInput();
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

  resetScanner(): void {
    this.code = '';
    this.error.set(null);
    this.reservation.set(null);
    this.checkedIn.set(false);
    this.duplicateScan.set(false);
    this.focusInput();
  }

  clearHistory(): void {
    this.recentScans.set([]);
  }

  outcomeTagColor(outcome: ScanOutcome): string {
    if (outcome === 'checked_in') return 'success';
    if (outcome === 'ready') return 'processing';
    if (outcome === 'duplicate' || outcome === 'blocked') return 'error';
    return 'warning';
  }

  outcomeLabel(outcome: ScanOutcome): string {
    if (outcome === 'checked_in') return 'Đã check-in';
    if (outcome === 'ready') return 'Chờ xác nhận';
    if (outcome === 'duplicate') return 'Quét trùng';
    if (outcome === 'blocked') return 'Bị chặn';
    return 'Không tìm thấy';
  }

  private pushHistory(res: Reservation, outcome: ScanOutcome, note?: string): void {
    const entry: RecentScanEntry = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      scannedAt: new Date(),
      code: res.reservationCode || res.id,
      movieTitle: res.showtime.movieTitle,
      seats: (res.seats || []).join(', ') || '—',
      outcome,
      note,
    };
    this.recentScans.update((list) => [entry, ...list].slice(0, MAX_RECENT_SCANS));
  }

  private pushNotFoundHistory(rawCode: string): void {
    const entry: RecentScanEntry = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      scannedAt: new Date(),
      code: rawCode.toUpperCase(),
      movieTitle: '—',
      seats: '—',
      outcome: 'not_found',
      note: 'Mã vé không tồn tại',
    };
    this.recentScans.update((list) => [entry, ...list].slice(0, MAX_RECENT_SCANS));
  }

  private focusInput(): void {
    setTimeout(() => {
      const el = this.codeInput()?.nativeElement;
      if (el) {
        el.focus();
        el.select();
      }
    }, 60);
  }

  checkinWindowStatus(res: Reservation): CheckinWindowBadge {
    return computeCheckinWindow(res, this.translate);
  }
}
