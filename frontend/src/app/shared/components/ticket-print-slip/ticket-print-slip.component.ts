import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { BarcodeComponent } from '@shared/components/barcode/barcode.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';

export interface PrintableTicketData {
  reservationCode: string;
  theaterName: string;
  movieTitle: string;
  roomName?: string | null;
  showTime: string | Date;
  showDate: string | Date;
  seats: string[];
  customerName: string;
  paymentMethod?: string | null;
  totalAmount: number;
  comboLines?: string[] | null;
  qrBase64?: string | null;
}

/**
 * Reusable K80 thermal ticket slip & print preview modal.
 * Used by both POS counter-sale and admin reservation lookup.
 * Falls back gracefully to Barcode + text code when no QR image is available.
 */
@Component({
  selector: 'app-ticket-print-slip',
  standalone: true,
  imports: [TranslatePipe, NzButtonModule, NzIconModule, NzModalModule, BarcodeComponent, CurrencyFormatPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (mode() === 'inline') {
      <div class="thermal-ticket-container p-5 rounded-[8px] bg-[var(--color-surface-elevated)] border border-dashed border-[var(--color-border)] text-left font-mono text-xs space-y-3">
        <div class="text-center pb-2 border-b border-dashed border-[var(--color-border)]">
          <h4 class="font-bold text-sm uppercase text-[var(--color-surface)] m-0">CINEPLEX CINEMAS</h4>
          <p class="text-xs text-[var(--color-text-secondary)] m-0 mt-0.5">{{ data().theaterName }}</p>
          <p class="text-xs text-[var(--color-text-secondary)] m-0">{{ 'pos.receiptType' | translate }}</p>
        </div>

        <div class="space-y-1 text-[var(--color-text-secondary)] text-xs">
          <div class="flex justify-between font-bold gap-2">
            <span>{{ 'pos.receiptCode' | translate }}</span>
            <span class="text-primary font-mono">{{ data().reservationCode }}</span>
          </div>
          <div class="flex justify-between gap-2">
            <span>{{ 'pos.receiptMovie' | translate }}</span>
            <span class="font-bold text-[var(--color-surface)] truncate max-w-[200px]">{{ data().movieTitle }}</span>
          </div>
          <div class="flex justify-between gap-2">
            <span>{{ 'pos.receiptRoom' | translate }}</span>
            <span>{{ data().roomName || ('pos.defaultRoom' | translate) }}</span>
          </div>
          <div class="flex justify-between tabular-nums gap-2">
            <span>{{ 'pos.receiptShowtime' | translate }}</span>
            <span>{{ formatTime(data().showTime) }} - {{ formatDate(data().showDate) }}</span>
          </div>
          <div class="flex justify-between font-bold gap-2">
            <span>{{ 'pos.receiptSeats' | translate }}</span>
            <span class="text-primary">{{ data().seats.join(', ') }}</span>
          </div>
          <div class="flex justify-between gap-2">
            <span>{{ 'pos.receiptCustomer' | translate }}</span>
            <span>{{ data().customerName }}</span>
          </div>
          @if (data().comboLines?.length) {
            <div class="pt-1.5 border-t border-dashed border-[var(--color-border)] space-y-0.5">
              <div class="font-bold text-[var(--color-surface)]">Combo bắp nước:</div>
              @for (line of data().comboLines!; track line) {
                <div class="text-[var(--color-text-secondary)]">• {{ line }}</div>
              }
            </div>
          }
          @if (data().paymentMethod) {
            <div class="flex justify-between gap-2">
              <span>{{ 'pos.receiptMethod' | translate }}</span>
              <span>{{ data().paymentMethod }}</span>
            </div>
          }
        </div>

        <div class="pt-2 border-t border-dashed border-[var(--color-border)] flex justify-between font-bold tabular-nums text-sm text-[var(--color-surface)]">
          <span>{{ 'pos.receiptTotal' | translate }}</span>
          <span>{{ data().totalAmount | currencyFormat }}</span>
        </div>

        <div class="pt-3 text-center flex flex-col items-center justify-center">
          @if (data().qrBase64) {
            <img
              [src]="'data:image/png;base64,' + data().qrBase64"
              [alt]="data().reservationCode"
              class="w-28 h-28 rounded-lg bg-white p-1"
            />
          } @else {
            <app-barcode [value]="data().reservationCode" />
          }
          <span class="text-xs text-[var(--color-muted)] mt-1 font-mono">*{{ data().reservationCode }}*</span>
          <p class="text-xs text-[var(--color-muted)] mt-2 italic m-0">{{ 'pos.receiptThanks' | translate }}</p>
        </div>
      </div>
    } @else {
      <button
        nz-button
        nzType="default"
        type="button"
        (click)="previewOpen.set(true)"
      >
        <nz-icon nzType="printer" aria-hidden="true" />
        {{ 'pos.printBtn' | translate }}
      </button>

      <nz-modal
        [nzVisible]="previewOpen()"
        [nzTitle]="'pos.receiptType' | translate"
        [nzFooter]="modalFooter"
        nzWidth="440px"
        (nzOnCancel)="previewOpen.set(false)"
      >
        <ng-container *nzModalContent>
          <app-ticket-print-slip [data]="data()" mode="inline" />
        </ng-container>
        <ng-template #modalFooter>
          <button nz-button type="button" (click)="previewOpen.set(false)">
            {{ 'common.cancel' | translate }}
          </button>
          <button nz-button nzType="primary" type="button" (click)="print()">
            <nz-icon nzType="printer" aria-hidden="true" />
            {{ 'pos.printBtn' | translate }}
          </button>
        </ng-template>
      </nz-modal>
    }
  `,
})
export class TicketPrintSlipComponent {
  readonly data = input.required<PrintableTicketData>();
  readonly mode = input<'inline' | 'button'>('button');
  readonly previewOpen = signal(false);

  formatTime(raw: string | Date): string {
    if (!raw) return '';
    if (raw instanceof Date) {
      return `${String(raw.getHours()).padStart(2, '0')}:${String(raw.getMinutes()).padStart(2, '0')}`;
    }
    return raw.slice(0, 5);
  }

  formatDate(raw: string | Date): string {
    if (!raw) return '';
    if (raw instanceof Date) {
      return `${String(raw.getDate()).padStart(2, '0')}/${String(raw.getMonth() + 1).padStart(2, '0')}/${raw.getFullYear()}`;
    }
    const parts = raw.slice(0, 10).split('-');
    return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : raw;
  }

  print() {
    window.print();
  }
}
