import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NzAvatarModule } from 'ng-zorro-antd/avatar';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzRateModule } from 'ng-zorro-antd/rate';
import { AuthStore } from '@core/auth/auth.store';
import { ToastService } from '@core/services/ui/toast.service';
import { errorMessage } from '@shared/utils/error.helper';
import {
  EngagementService,
  MovieReviewsSummaryDto,
  ReviewEligibilityDto,
} from '@domain/engagement/engagement.service';

@Component({
  selector: 'app-movie-reviews-panel',
  imports: [DatePipe, FormsModule, NzAvatarModule, NzButtonModule, NzInputModule, NzRateModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="py-4 space-y-6">
      @if (summary(); as s) {
        <div class="flex flex-wrap items-center gap-4 pb-4 border-b border-[var(--color-border)]">
          <div class="text-3xl font-bold tabular-nums text-[var(--color-surface)]">{{ s.averageRating.toFixed(1) }}</div>
          <div>
            <nz-rate [ngModel]="s.averageRating" nzDisabled nzAllowHalf class="text-sm"></nz-rate>
            <div class="text-xs text-[var(--color-muted)] mt-0.5 tabular-nums">{{ s.totalReviews }} đánh giá xác thực từ khán giả đã xem</div>
          </div>
        </div>

        @if (isAuthenticated()) {
          @if (eligibility()?.canReview) {
            <div class="rounded-[8px] border border-[var(--color-border)] bg-surface-card p-4 space-y-3">
              <div class="text-sm font-semibold text-[var(--color-surface)]">Viết đánh giá của bạn</div>
              <nz-rate [(ngModel)]="rating"></nz-rate>
              <textarea nz-input rows="3" [(ngModel)]="comment" maxlength="1000" placeholder="Chia sẻ cảm nhận sau khi xem phim..."></textarea>
              <div class="flex justify-end">
                <button nz-button nzType="primary" [nzLoading]="submitting()" [disabled]="rating < 1" (click)="submit()">
                  Gửi đánh giá
                </button>
              </div>
            </div>
          } @else if (eligibility()?.reason) {
            <div class="rounded-[8px] border border-[var(--color-border)] bg-[var(--color-surface-elevated)] px-4 py-3 text-xs text-[var(--color-muted)]">
              {{ eligibility()?.reason }}
            </div>
          }
        } @else {
          <div class="rounded-[8px] border border-[var(--color-border)] bg-[var(--color-surface-elevated)] px-4 py-3 text-xs text-[var(--color-muted)]">
            Đăng nhập bằng tài khoản đã mua vé để viết đánh giá xác thực.
          </div>
        }

        <div class="space-y-4">
          @for (review of s.items; track review.id) {
            <div class="flex gap-3 border-b border-[var(--color-border)] pb-4 last:border-0">
              <nz-avatar [nzText]="review.username.slice(0, 1).toUpperCase()" [nzSize]="40" class="shrink-0"></nz-avatar>
              <div class="space-y-1 min-w-0">
                <div class="flex flex-wrap items-center gap-2">
                  <span class="font-semibold text-sm text-[var(--color-surface)]">{{ review.username }}</span>
                  <nz-rate [ngModel]="review.rating" nzDisabled class="text-xs"></nz-rate>
                  <span class="text-xs text-emerald-600 dark:text-emerald-400">Đã mua vé</span>
                </div>
                @if (review.comment) {
                  <p class="text-sm text-[var(--color-text-secondary)] m-0">{{ review.comment }}</p>
                }
                <span class="text-xs text-[var(--color-muted)] tabular-nums">{{ review.createdAt | date: 'HH:mm dd/MM/yyyy' }}</span>
              </div>
            </div>
          } @empty {
            <p class="text-sm text-[var(--color-muted)] text-center py-8 m-0">Chưa có đánh giá xác thực nào cho phim này.</p>
          }
        </div>
      }
    </div>
  `,
})
export class MovieReviewsPanelComponent {
  private readonly engagement = inject(EngagementService);
  private readonly authStore = inject(AuthStore);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly movieId = input.required<number>();
  readonly isAuthenticated = this.authStore.isAuthenticated;

  readonly summary = signal<MovieReviewsSummaryDto | null>(null);
  readonly eligibility = signal<ReviewEligibilityDto | null>(null);
  readonly submitting = signal(false);

  rating = 5;
  comment = '';

  constructor() {
    effect(() => {
      const id = this.movieId();
      if (id > 0) this.load(id);
    });
  }

  private load(movieId: number): void {
    this.engagement
      .getMovieReviews(movieId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => this.summary.set(data),
        error: () => this.summary.set({ averageRating: 0, totalReviews: 0, items: [] }),
      });

    if (this.authStore.isAuthenticated()) {
      this.engagement
        .getReviewEligibility(movieId)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (e) => this.eligibility.set(e),
          error: () => this.eligibility.set(null),
        });
    } else {
      this.eligibility.set(null);
    }
  }

  submit(): void {
    const id = this.movieId();
    if (!id || this.rating < 1) return;
    this.submitting.set(true);
    this.engagement
      .submitReview(id, this.rating, this.comment)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.comment = '';
          this.toast.createNotification({ type: 'success', title: 'Cảm ơn bạn', message: 'Đã đăng đánh giá xác thực.' });
          this.load(id);
        },
        error: (err) => {
          this.submitting.set(false);
          this.toast.createNotification({ type: 'error', title: 'Không thể gửi đánh giá', message: errorMessage(err) });
        },
      });
  }
}
