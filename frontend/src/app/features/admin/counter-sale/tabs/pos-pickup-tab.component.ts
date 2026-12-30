import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { TicketPrintSlipComponent } from '@shared/components/ticket-print-slip/ticket-print-slip.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { ToastService } from '@core/services/ui/toast.service';
import { Reservation } from '@domain/reservation/models/reservation.model';
import {
  ComboOrderDto,
  CounterOpsService,
} from '@domain/reservation/data-access/counter-ops.service';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-pos-pickup-tab',
  imports: [
    FormsModule,
    DatePipe,
    TranslatePipe,
    NzButtonModule,
    LucideAngularModule,
    NzInputModule,
    NzTableModule,
    NzTagModule,
    CurrencyFormatPipe,
    AsyncViewComponent,
    TicketPrintSlipComponent,
    PreventDoubleClickDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './pos-pickup-tab.component.html',
})
export class PosPickupTabComponent implements OnInit {
  private readonly ops = inject(CounterOpsService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  lookupCode = '';
  queueQuery = '';

  readonly searching = signal(false);
  readonly collectingTicket = signal(false);
  readonly loadingQueue = signal(false);
  readonly queueError = signal<string | null>(null);
  readonly found = signal<Reservation | null>(null);
  readonly phoneResults = signal<Reservation[]>([]);
  readonly queue = signal<ComboOrderDto[]>([]);

  readonly linkedCombos = computed(() => {
    const code = this.found()?.reservationCode;
    if (!code) return [];
    return this.queue().filter((o) => o.reservationCode === code);
  });

  readonly linkedComboLines = computed(() =>
    this.linkedCombos().flatMap((o) => o.items.map((i) => `${i.name} × ${i.quantity}`)),
  );

  ngOnInit(): void {
    this.loadQueue();
  }

  private looksLikePhone(raw: string): boolean {
    const cleaned = raw.replace(/[\s\-()]/g, '');
    return /^\+?\d{6,15}$/.test(cleaned);
  }

  selectPhoneResult(res: Reservation): void {
    this.found.set(res);
    this.phoneResults.set([]);
    this.lookupCode = res.reservationCode;
    this.ops
      .listPendingComboOrders(res.reservationCode)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (pending) => {
          if (pending.length > 0) {
            this.queue.update((curr) => {
              const map = new Map(curr.map((o) => [o.orderCode, o]));
              pending.forEach((p) => map.set(p.orderCode, p));
              return [...map.values()];
            });
          }
        },
        error: () => {
          // Queue already loaded; ignore supplemental fetch errors.
        },
      });
  }

  search(): void {
    const query = this.lookupCode.trim();
    if (!query) return;
    this.searching.set(true);
    this.found.set(null);
    this.phoneResults.set([]);

    if (this.looksLikePhone(query)) {
      this.ops
        .searchOrdersByPhone(query)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (list) => {
            this.searching.set(false);
            if (list.length === 0) {
              this.toast.createNotification({
                type: 'info',
                title: this.translate.instant('pos.pickup.ticketTitle'),
                message: 'Không tìm thấy đơn đặt nào trong 30 ngày gần đây cho số điện thoại này.',
              });
              return;
            }
            if (list.length === 1) {
              this.selectPhoneResult(list[0]);
              return;
            }
            this.phoneResults.set(list);
          },
          error: (err) => {
            this.searching.set(false);
            this.toast.createNotification({
              type: 'error',
              title: this.translate.instant('pos.pickup.ticketTitle'),
              message: errorMessage(err),
            });
          },
        });
      return;
    }

    forkJoin({
      res: this.ops.lookupOrder(query),
      pending: this.ops.listPendingComboOrders(query),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ res, pending }) => {
          this.found.set(res);
          // Merge any linked combos into queue state without losing existing items
          if (pending.length > 0) {
            this.queue.update((curr) => {
              const map = new Map(curr.map((o) => [o.orderCode, o]));
              pending.forEach((p) => map.set(p.orderCode, p));
              return [...map.values()];
            });
          }
          this.searching.set(false);
        },
        error: (err) => {
          this.searching.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.pickup.ticketTitle'),
            message: errorMessage(err),
          });
        },
      });
  }

  collectTicket(code: string): void {
    this.collectingTicket.set(true);
    this.ops
      .collectTickets(code)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (updated) => {
          this.collectingTicket.set(false);
          this.found.set(updated);
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('pos.pickup.ticketTitle'),
            message: this.translate.instant('pos.pickup.collectSuccess'),
          });
        },
        error: (err) => {
          this.collectingTicket.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.pickup.ticketTitle'),
            message: errorMessage(err),
          });
        },
      });
  }

  collectAll(reservationCode: string): void {
    const combos = this.linkedCombos();
    this.collectingTicket.set(true);
    const ticketCall = this.ops.collectTickets(reservationCode);
    const comboCalls = combos.map((c) => this.ops.collectComboOrder(c.orderCode));

    forkJoin({
      ticket: ticketCall,
      combos: comboCalls.length > 0 ? forkJoin(comboCalls) : of([]),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ ticket }) => {
          this.collectingTicket.set(false);
          this.found.set(ticket);
          const doneCodes = new Set(combos.map((c) => c.orderCode));
          this.queue.update((list) => list.filter((o) => !doneCodes.has(o.orderCode)));
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('pos.pickup.ticketTitle'),
            message: `Đã giao vé + ${combos.length} đơn combo thành công.`,
          });
        },
        error: (err) => {
          this.collectingTicket.set(false);
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.pickup.ticketTitle'),
            message: errorMessage(err),
          });
        },
      });
  }

  loadQueue(): void {
    this.loadingQueue.set(true);
    this.queueError.set(null);
    this.ops
      .listPendingComboOrders(this.queueQuery)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => {
          this.queue.set(list);
          this.loadingQueue.set(false);
        },
        error: (err) => {
          this.queueError.set(errorMessage(err));
          this.loadingQueue.set(false);
        },
      });
  }

  collectCombo(orderCode: string): void {
    this.ops
      .collectComboOrder(orderCode)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.queue.update((list) => list.filter((o) => o.orderCode !== orderCode));
          this.toast.createNotification({
            type: 'success',
            title: this.translate.instant('pos.pickup.comboQueueTitle'),
            message: this.translate.instant('pos.pickup.collectComboSuccess'),
          });
        },
        error: (err) => {
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.pickup.comboQueueTitle'),
            message: errorMessage(err),
          });
        },
      });
  }
}
