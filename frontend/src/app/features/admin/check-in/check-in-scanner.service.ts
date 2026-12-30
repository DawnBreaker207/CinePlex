import { Injectable } from '@angular/core';

@Injectable()
export class CheckInScannerService {
  private mediaStream: MediaStream | null = null;
  private scanIntervalId: ReturnType<typeof setInterval> | null = null;
  private audioCtx: AudioContext | null = null;

  async startCamera(
    video: HTMLVideoElement | undefined,
    onDetected: (code: string) => void,
    fallbackDeniedMsg: string,
    unsupportedMsg: string,
  ): Promise<string | null> {
    try {
      if (!navigator.mediaDevices?.getUserMedia) {
        return unsupportedMsg;
      }
      this.mediaStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 640 }, height: { ideal: 480 } },
      });
      if (video) {
        video.srcObject = this.mediaStream;
        await video.play();
        this.startScanning(video, onDetected);
      }
      return null;
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : '';
      return message || fallbackDeniedMsg;
    }
  }

  stopCamera(video?: HTMLVideoElement): void {
    if (this.scanIntervalId) {
      clearInterval(this.scanIntervalId);
      this.scanIntervalId = null;
    }
    if (this.mediaStream) {
      this.mediaStream.getTracks().forEach((track) => track.stop());
      this.mediaStream = null;
    }
    if (video) {
      video.srcObject = null;
    }
  }

  dispose(video?: HTMLVideoElement): void {
    this.stopCamera(video);
    if (this.audioCtx) {
      void this.audioCtx.close().catch(() => undefined);
      this.audioCtx = null;
    }
  }

  playScanBeep(tone: 'scan' | 'success' | 'error' = 'scan'): void {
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
        this.beep(ctx, 'sine', 1300, 1800, 0.2, ctx.currentTime, 0.08);
      } else if (tone === 'success') {
        const now = ctx.currentTime;
        this.beep(ctx, 'sine', 880, null, 0.25, now, 0.1);
        this.beep(ctx, 'sine', 1320, null, 0.25, now + 0.1, 0.15);
      } else {
        this.beep(ctx, 'sawtooth', 280, null, 0.2, ctx.currentTime, 0.25);
      }
    } catch {
      // Ignore WebAudio autoplay/permission errors
    }
  }

  private beep(
    ctx: AudioContext,
    type: OscillatorType,
    startFreq: number,
    endFreq: number | null,
    gainStart: number,
    startAt: number,
    duration: number,
  ): void {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = type;
    osc.frequency.setValueAtTime(startFreq, startAt);
    if (endFreq !== null) {
      osc.frequency.exponentialRampToValueAtTime(endFreq, startAt + duration);
    }
    gain.gain.setValueAtTime(gainStart, startAt);
    gain.gain.exponentialRampToValueAtTime(0.01, startAt + duration);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(startAt);
    osc.stop(startAt + duration);
  }

  private startScanning(video: HTMLVideoElement, onDetected: (code: string) => void): void {
    if (!('BarcodeDetector' in window)) return;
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
        const detectedCode = barcodes[0]?.rawValue?.trim();
        if (detectedCode) {
          this.playScanBeep('scan');
          onDetected(detectedCode);
        }
      } catch {
        // Ignore transient BarcodeDetector frame errors
      }
    }, 500);
  }
}
