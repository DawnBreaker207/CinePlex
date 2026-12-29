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
import { ToastService } from '@core/services/toast/toast.service';
import { WakeLockService } from '@core/services/wake-lock.service';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { Reservation } from '@domain/reservation/models/reservation.model';
import { TicketStubComponent } from '@shared/components/ticket-stub/ticket-stub.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';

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
  templateUrl: './check-in.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CheckInComponent implements OnDestroy {
  private reservationService = inject(ReservationService);
  private translate = inject(TranslateService);
  private toast = inject(ToastService);
  private wakeLock = inject(WakeLockService);

  readonly videoElement = viewChild<ElementRef<HTMLVideoElement>>('videoElement');

  code = '';
  loading = signal(false);
  error = signal<string | null>(null);
  reservation = signal<Reservation | null>(null);
  checkedIn = signal(false);
  cameraOpen = signal(false);
  cameraError = signal<string | null>(null);

  private mediaStream: MediaStream | null = null;
  private scanIntervalId: ReturnType<typeof setInterval> | null = null;
  private audioCtx: AudioContext | null = null;

  ngOnDestroy(): void {
    this.stopCamera();
    void this.wakeLock.release();
    if (this.audioCtx) {
      void this.audioCtx.close().catch(() => undefined);
      this.audioCtx = null;
    }
  }

  formatTime(raw: string | Date | undefined | null): string {
    if (!raw) return '--:--';
    const str = String(raw);
    if (/^\d{2}:\d{2}/.test(str)) return str.slice(0, 5);
    const d = new Date(str);
    return Number.isNaN(d.getTime())
      ? '--:--'
      : d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  }

  toggleCamera() {
    const willOpen = !this.cameraOpen();
    this.cameraOpen.set(willOpen);
    if (willOpen) {
      void this.wakeLock.acquire();
      setTimeout(() => this.startCamera(), 100);
    } else {
      this.stopCamera();
      void this.wakeLock.release();
    }
  }

  async startCamera() {
    this.cameraError.set(null);
    try {
      if (!navigator.mediaDevices?.getUserMedia) {
        this.cameraError.set(this.translate.instant('checkin.cameraUnsupported'));
        return;
      }
      this.mediaStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 640 }, height: { ideal: 480 } },
      });
      const video = this.videoElement()?.nativeElement;
      if (video) {
        video.srcObject = this.mediaStream;
        await video.play();
        this.startScanning(video);
      }
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : '';
      this.cameraError.set(message || this.translate.instant('checkin.cameraDenied'));
    }
  }

  stopCamera() {
    if (this.scanIntervalId) {
      clearInterval(this.scanIntervalId);
      this.scanIntervalId = null;
    }
    if (this.mediaStream) {
      this.mediaStream.getTracks().forEach((track) => track.stop());
      this.mediaStream = null;
    }
    const video = this.videoElement()?.nativeElement;
    if (video) {
      video.srcObject = null;
    }
  }

  private playScanBeep(tone: 'scan' | 'success' | 'error' = 'scan') {
    try {
      if (!this.audioCtx) {
        const win = window as Window & { webkitAudioContext?: typeof AudioContext };
        const AudioContextClass = window.AudioContext || win.webkitAudioContext;
        if (!AudioContextClass) return;
        this.audioCtx = new AudioContextClass();
      }
      const ctx = this.audioCtx;
      if (ctx.state === 'suspended') {
        void ctx.resume().catch(() => undefined);
      }

      if (tone === 'scan') {
        // High-pitched quick POS scanner chirp (1300Hz -> 1800Hz)
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(1300, ctx.currentTime);
        osc.frequency.exponentialRampToValueAtTime(1800, ctx.currentTime + 0.08);
        gain.gain.setValueAtTime(0.2, ctx.currentTime);
        gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.08);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start();
        osc.stop(ctx.currentTime + 0.08);
      } else if (tone === 'success') {
        // 2-tone melodic success chime (880Hz -> 1320Hz)
        const now = ctx.currentTime;
        const osc1 = ctx.createOscillator();
        const gain1 = ctx.createGain();
        osc1.frequency.setValueAtTime(880, now);
        gain1.gain.setValueAtTime(0.25, now);
        gain1.gain.exponentialRampToValueAtTime(0.01, now + 0.1);
        osc1.connect(gain1);
        gain1.connect(ctx.destination);
        osc1.start(now);
        osc1.stop(now + 0.1);

        const osc2 = ctx.createOscillator();
        const gain2 = ctx.createGain();
        osc2.frequency.setValueAtTime(1320, now + 0.1);
        gain2.gain.setValueAtTime(0.25, now + 0.1);
        gain2.gain.exponentialRampToValueAtTime(0.01, now + 0.25);
        osc2.connect(gain2);
        gain2.connect(ctx.destination);
        osc2.start(now + 0.1);
        osc2.stop(now + 0.25);
      } else {
        // Low buzzer for invalid/error (300Hz)
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sawtooth';
        osc.frequency.setValueAtTime(280, ctx.currentTime);
        gain.gain.setValueAtTime(0.2, ctx.currentTime);
        gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.25);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start();
        osc.stop(ctx.currentTime + 0.25);
      }
    } catch {
      // Ignore WebAudio autoplay/permission errors
    }
  }

  private startScanning(video: HTMLVideoElement) {
    if ('BarcodeDetector' in window) {
      const win = window as Window & {
        BarcodeDetector?: new (options?: { formats: string[] }) => {
          detect(image: ImageBitmapSource): Promise<Array<{ rawValue: string }>>;
        };
      };
      if (!win.BarcodeDetector) return;
      const detector = new win.BarcodeDetector({
        formats: ['qr_code', 'code_128', 'ean_13', 'code_39'],
      });
      this.scanIntervalId = setInterval(async () => {
        try {
          const barcodes = await detector.detect(video);
          if (barcodes.length > 0) {
            const detectedCode = barcodes[0].rawValue;
            if (detectedCode && detectedCode.trim()) {
              this.playScanBeep('scan');
              this.code = detectedCode.trim();
              this.stopCamera();
              this.cameraOpen.set(false);
              this.search();
            }
          }
        } catch {
          // Ignore transient BarcodeDetector frame errors
        }
      }, 500);
    }
  }

  search() {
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
        this.playScanBeep('error');
        this.error.set(this.translate.instant('checkin.notFound'));
        this.loading.set(false);
      },
    });
  }

  confirm() {
    const res = this.reservation();
    if (!res || this.loading()) return;
    this.loading.set(true);
    this.error.set(null);
    this.reservationService.checkIn(res.reservationCode || this.code.trim()).subscribe({
      next: (updated) => {
        this.playScanBeep('success');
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
        this.playScanBeep('error');
        this.error.set(
          typeof err?.message === 'string' && err.message
            ? err.message
            : this.translate.instant('checkin.notFound'),
        );
        this.loading.set(false);
      },
    });
  }

  isCheckedIn() {
    return this.checkedIn();
  }

  ticketMeta(res: Reservation) {
    const t = this.translate.instant.bind(this.translate);
    const rawTime = String(res.showtime.showTime ?? '');
    const timeText = /^\d{2}:\d{2}/.test(rawTime)
      ? rawTime.slice(0, 5)
      : new Date(res.showtime.showTime).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
    const theaterValue = res.showtime.theaterLocation
      ? `${res.showtime.theaterName} • ${res.showtime.theaterLocation}`
      : res.showtime.theaterName;
    return [
      {
        label: t('checkin.theater'),
        value: theaterValue,
      },
      {
        label: t('checkin.showtime'),
        value: `${new Date(res.showtime.showDate).toLocaleDateString('vi-VN')} ${timeText}`,
        accent: true,
      },
      { label: t('checkin.customer'), value: res.user.username },
      {
        label: t('checkin.seats'),
        value: res.seats.join(', '),
      },
    ];
  }

  checkinWindowStatus(res: Reservation): { status: 'VALID' | 'EARLY' | 'LATE'; text: string; badgeClass: string } {
    try {
      const showDate = new Date(res.showtime.showDate);
      const rawTime = String(res.showtime.showTime ?? '');
      let hours = 0;
      let minutes = 0;
      if (/^\d{2}:\d{2}/.test(rawTime)) {
        const [h, m] = rawTime.split(':').map(Number);
        hours = h || 0;
        minutes = m || 0;
      } else {
        const showTime = new Date(res.showtime.showTime);
        hours = showTime.getHours();
        minutes = showTime.getMinutes();
      }
      const showDateTime = new Date(showDate.getFullYear(), showDate.getMonth(), showDate.getDate(), hours, minutes);
      const now = new Date();
      const openWindow = new Date(showDateTime.getTime() - 30 * 60 * 1000);
      const closeWindow = new Date(showDateTime.getTime() + 20 * 60 * 1000);

      if (now < openWindow) {
        return {
          status: 'EARLY',
          text: this.translate.instant('checkin.windowEarly'),
          badgeClass: 'text-amber-500 bg-amber-500/10 border-amber-500/30',
        };
      }
      if (now > closeWindow) {
        return {
          status: 'LATE',
          text: this.translate.instant('checkin.windowLate'),
          badgeClass: 'text-red-500 bg-red-500/10 border-red-500/30',
        };
      }
      return {
        status: 'VALID',
        text: this.translate.instant('checkin.windowValid'),
        badgeClass: 'text-emerald-500 bg-emerald-500/10 border-emerald-500/30',
      };
    } catch {
      return {
        status: 'VALID',
        text: this.translate.instant('checkin.windowValidShort'),
        badgeClass: 'text-emerald-500 bg-emerald-500/10 border-emerald-500/30',
      };
    }
  }
}
