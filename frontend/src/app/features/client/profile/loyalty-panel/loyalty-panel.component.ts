import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { forkJoin } from 'rxjs';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzTableModule } from 'ng-zorro-antd/table';
import { EngagementService, LoyaltySummaryDto, WaitlistDto } from '@domain/engagement/engagement.service';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-loyalty-panel',
  imports: [DatePipe, NzButtonModule, NzTagModule, NzTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="p-6 space-y-6">
      @if (loyalty(); as l) {
        <div class="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card p-4">
            <div class="text-xs text-[var(--color-muted)]">Số dư điểm hiện tại</div>
            <div class="text-2xl font-bold tabular-nums text-[var(--color-surface)] mt-1">{{ l.balance }} điểm</div>
            <div class="text-xs text-[var(--color-muted)] mt-1">10.000đ = 1 điểm · 100 điểm = 10.000đ ưu đãi</div>
          </div>
          <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card p-4">
            <div class="text-xs text-[var(--color-muted)]">Hạng thành viên</div>
            <div class="mt-2"><nz-tag [nzColor]="l.tier === 'GOLD' ? 'warning' : l.tier === 'SILVER' ? 'processing' : 'default'" class="m-0">{{ l.tier }}</nz-tag></div>
            <div class="text-xs text-[var(--color-muted)] mt-2 tabular-nums">
              @if (l.nextTierPoints > 0) { Còn {{ l.nextTierPoints }} điểm lên hạng kế tiếp } @else { Đã đạt hạng cao nhất }
            </div>
          </div>
          <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card p-4 flex flex-col justify-between gap-3">
            <div class="text-xs text-[var(--color-muted)]">Đổi điểm nhanh (100 điểm = Voucher 10.000đ)</div>
            <button nz-button nzType="primary" [disabled]="l.balance < 100 || redeeming()" [nzLoading]="redeeming()" (click)="redeem(100)">
              Đổi 100 điểm lấy Voucher
            </button>
            @if (l.lastIssuedVoucherCode) {
              <div class="text-xs text-emerald-600 dark:text-emerald-400 font-mono">
                Mã mới: <strong>{{ l.lastIssuedVoucherCode }}</strong> (đã thêm vào ví Voucher)
              </div>
            }
          </div>
        </div>

        <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card overflow-hidden">
          <div class="px-4 py-3 border-b border-[var(--color-border)] text-sm font-semibold text-[var(--color-surface)]">
            Lịch sử điểm thưởng
          </div>
          <nz-table [nzData]="l.transactions" [nzFrontPagination]="false" [nzShowPagination]="false" nzNoResult="Chưa có giao dịch điểm nào.">
            <thead>
              <tr>
                <th>Loại</th>
                <th>Nội dung</th>
                <th class="text-right">Điểm</th>
                <th class="text-right">Thời gian</th>
              </tr>
            </thead>
            <tbody>
              @for (tx of l.transactions; track tx.id) {
                <tr>
                  <td><nz-tag [nzColor]="tx.points >= 0 ? 'success' : 'warning'" class="m-0">{{ tx.txType }}</nz-tag></td>
                  <td class="text-sm">{{ tx.description || tx.referenceCode }}</td>
                  <td class="text-right font-semibold tabular-nums" [class]="tx.points >= 0 ? 'text-emerald-600' : 'text-amber-600'">
                    {{ tx.points > 0 ? '+' : '' }}{{ tx.points }}
                  </td>
                  <td class="text-right text-xs text-[var(--color-muted)] tabular-nums">{{ tx.createdAt | date: 'HH:mm dd/MM/yyyy' }}</td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      }

      @if (waitlist().length > 0) {
        <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card overflow-hidden">
          <div class="px-4 py-3 border-b border-[var(--color-border)] text-sm font-semibold text-[var(--color-surface)]">
            Danh sách chờ suất chiếu ({{ waitlist().length }})
          </div>
          <nz-table [nzData]="waitlist()" [nzFrontPagination]="false" [nzShowPagination]="false">
            <thead>
              <tr>
                <th>Mã suất chiếu</th>
                <th>Số ghế</th>
                <th>Trạng thái</th>
                <th class="text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody>
              @for (w of waitlist(); track w.id) {
                <tr>
                  <td class="font-mono text-sm">#{{ w.showtimeId }}</td>
                  <td class="tabular-nums">{{ w.seatCount }} ghế</td>
                  <td><nz-tag [nzColor]="w.status === 'NOTIFIED' ? 'success' : 'processing'" class="m-0">{{ w.status }}</nz-tag></td>
                  <td class="text-right">
                    <button nz-button nzType="default" nzSize="small" (click)="leaveWaitlist(w.showtimeId)">Hủy chờ</button>
                  </td>
                </tr>
              }
            </tbody>
          </nz-table>
        </div>
      }
    </div>
  `,
})
export class LoyaltyPanelComponent implements OnInit {
  private readonly engagement = inject(EngagementService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loyalty = signal<LoyaltySummaryDto | null>(null);
  readonly waitlist = signal<WaitlistDto[]>([]);
  readonly redeeming = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    forkJoin({
      loyalty: this.engagement.getMyLoyalty(),
      waitlist: this.engagement.getMyWaitlist(),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ loyalty, waitlist }) => {
          this.loyalty.set(loyalty);
          this.waitlist.set(waitlist);
        },
        error: () => {
          this.loyalty.set({ balance: 0, lifetimeEarned: 0, tier: 'MEMBER', nextTierPoints: 200, transactions: [] });
        },
      });
  }

  redeem(points: number): void {
    this.redeeming.set(true);
    this.engagement
      .redeemPoints(points, `Đổi ${points} điểm thưởng`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (summary) => {
          this.redeeming.set(false);
          this.loyalty.set(summary);
          const codeNote = summary.lastIssuedVoucherCode
            ? ` Mã voucher ${summary.lastIssuedVoucherCode} đã được thêm vào ví Voucher.`
            : '';
          this.toast.createNotification({
            type: 'success',
            title: 'Đổi điểm thành công',
            message: `Đã đổi ${points} điểm thưởng.${codeNote}`,
          });
        },
        error: (err) => {
          this.redeeming.set(false);
          this.toast.createNotification({ type: 'error', title: 'Không thể đổi điểm', message: errorMessage(err) });
        },
      });
  }

  leaveWaitlist(showtimeId: number): void {
    this.engagement
      .leaveWaitlist(showtimeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.waitlist.update((list) => list.filter((w) => w.showtimeId !== showtimeId));
          this.toast.createNotification({ type: 'success', title: 'Đã hủy chờ vé', message: `Suất chiếu #${showtimeId}` });
        },
      });
  }
}
