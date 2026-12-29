import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { ToastService } from '@core/services/toast/toast.service';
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
    NzIconDirective,
    NzInputModule,
    NzTableModule,
    NzTagModule,
    CurrencyFormatPipe,
    AsyncViewComponent,
    PreventDoubleClickDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="space-y-5">
      <!-- LOOKUP & COLLECT PAPER TICKET -->
      <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] p-5 space-y-4">
        <div>
          <h3 class="text-sm font-bold text-[var(--color-surface)] m-0">
            {{ 'pos.pickup.ticketTitle' | translate }}
          </h3>
          <p class="text-xs text-[var(--color-muted)] m-0 mt-0.5">
            {{ 'pos.pickup.ticketSubtitle' | translate }}
          </p>
        </div>

        <div class="flex flex-col sm:flex-row gap-2">
          <input
            nz-input
            class="flex-1 rounded-xl font-mono uppercase"
            [placeholder]="'pos.pickup.lookupPlaceholder' | translate"
            [(ngModel)]="lookupCode"
            (keyup.enter)="search()"
          />
          <button
            nz-button
            nzType="primary"
            class="h-9 px-5 rounded-full font-semibold inline-flex items-center gap-1.5"
            [nzLoading]="searching()"
            (click)="search()"
          >
            <nz-icon nzType="search" aria-hidden="true" />
            {{ 'common.search' | translate }}
          </button>
        </div>

        @if (found(); as res) {
          <div class="rounded-xl border border-[var(--color-border)] bg-[var(--color-surface-elevated)] p-4 flex flex-col md:flex-row justify-between items-start md:items-center gap-4">
            <div class="space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-mono font-bold text-sm text-primary">{{ res.reservationCode }}</span>
                <nz-tag [nzColor]="res.reservationStatus === 'CONFIRMED' ? 'success' : 'default'" class="m-0 rounded-full text-xs">
                  {{ res.reservationStatus }}
                </nz-tag>
                @if (res.collectedAt) {
                  <nz-tag nzColor="cyan" class="m-0 rounded-full text-xs">
                    {{ 'pos.pickup.collectedBadge' | translate }} · {{ res.collectedAt | date: 'HH:mm dd/MM' }}
                  </nz-tag>
                }
              </div>
              <div class="text-sm font-semibold text-[var(--color-surface)]">
                {{ res.showtime.movieTitle }} — {{ res.showtime.theaterName }}
              </div>
              <div class="text-xs text-[var(--color-text-secondary)] tabular-nums">
                {{ 'pos.pickup.seats' | translate }}: {{ res.seats.join(', ') }} · {{ res.totalAmount | currencyFormat }}
              </div>
            </div>

            <button
              nz-button
              nzType="primary"
              class="h-9 px-5 rounded-full font-semibold shrink-0"
              dawnPreventDoubleClick
              [nzLoading]="collectingTicket()"
              [disabled]="res.reservationStatus !== 'CONFIRMED' || !!res.collectedAt || collectingTicket()"
              (click)="collectTicket(res.reservationCode)"
            >
              <nz-icon nzType="check-circle" aria-hidden="true" />
              {{ (res.collectedAt ? 'pos.pickup.alreadyCollected' : 'pos.pickup.collectBtn') | translate }}
            </button>
          </div>
        }
      </div>

      <!-- PENDING COMBO PICKUP QUEUE -->
      <div class="bg-surface-card rounded-2xl border border-[var(--color-border)] overflow-hidden px-4 pb-4 pt-4 space-y-3">
        <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-2">
          <h3 class="text-sm font-bold text-[var(--color-surface)] m-0">
            {{ 'pos.pickup.comboQueueTitle' | translate }}
          </h3>
          <div class="flex items-center gap-2 w-full sm:w-auto">
            <input
              nz-input
              class="w-full sm:w-60 rounded-xl"
              [placeholder]="'pos.pickup.queueSearch' | translate"
              [(ngModel)]="queueQuery"
              (keyup.enter)="loadQueue()"
            />
            <button
              nz-button
              nzType="default"
              class="h-8 px-3 rounded-full text-xs inline-flex items-center gap-1"
              [nzLoading]="loadingQueue()"
              (click)="loadQueue()"
            >
              <nz-icon nzType="reload" aria-hidden="true" />
              {{ 'common.reload' | translate }}
            </button>
          </div>
        </div>

        <app-async-view
          [loading]="loadingQueue()"
          [error]="queueError()"
          [empty]="!loadingQueue() && !queueError() && queue().length === 0"
          [emptyText]="'pos.pickup.comboQueueEmpty' | translate"
          (retry)="loadQueue()"
        >
        <nz-table
          class="admin-dense-table"
          [nzData]="queue()"
          [nzLoading]="loadingQueue()"
          [nzFrontPagination]="true"
          [nzPageSize]="10"
          [nzNoResult]="'pos.pickup.comboQueueEmpty' | translate"
        >
          <thead>
            <tr>
              <th>{{ 'pos.pickup.orderCode' | translate }}</th>
              <th>{{ 'pos.customerName' | translate }}</th>
              <th>{{ 'pos.pickup.items' | translate }}</th>
              <th class="text-right">{{ 'common.total' | translate }}</th>
              <th class="text-right">{{ 'common.actions' | translate }}</th>
            </tr>
          </thead>
          <tbody>
            @for (order of queue(); track order.orderCode) {
              <tr>
                <td>
                  <span class="font-mono text-xs font-semibold text-primary">{{ order.orderCode }}</span>
                </td>
                <td class="text-sm text-[var(--color-surface)]">{{ order.customerName || '—' }}</td>
                <td class="text-xs text-[var(--color-text-secondary)]">
                  @for (i of order.items; track i.comboId) {
                    <span class="mr-2">{{ i.name }} × {{ i.quantity }}</span>
                  }
                </td>
                <td class="text-right font-semibold tabular-nums whitespace-nowrap">
                  {{ order.totalAmount | currencyFormat }}
                </td>
                <td class="text-right whitespace-nowrap">
                  <button
                    nz-button
                    nzType="primary"
                    nzSize="small"
                    class="rounded-full px-3"
                    dawnPreventDoubleClick
                    (click)="collectCombo(order.orderCode)"
                  >
                    {{ 'pos.pickup.collectComboBtn' | translate }}
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </nz-table>
        </app-async-view>
      </div>
    </div>
  `,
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
  readonly queue = signal<ComboOrderDto[]>([]);

  ngOnInit(): void {
    this.loadQueue();
  }

  search(): void {
    if (!this.lookupCode.trim()) return;
    this.searching.set(true);
    this.found.set(null);
    this.ops
      .lookupOrder(this.lookupCode)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.found.set(res);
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
