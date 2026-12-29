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
  templateUrl: './loyalty-panel.component.html',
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
