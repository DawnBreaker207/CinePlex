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
  templateUrl: './movie-reviews-panel.component.html',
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
