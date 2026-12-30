import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { map } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';
import { silent } from '@core/constants/http-context.tokens';

export interface LoyaltyTxDto {
  id: number;
  txType: string;
  points: number;
  referenceCode: string;
  description: string | null;
  createdAt: string;
}

export interface LoyaltySummaryDto {
  balance: number;
  lifetimeEarned: number;
  tier: 'MEMBER' | 'SILVER' | 'GOLD' | string;
  nextTierPoints: number;
  lastIssuedVoucherCode?: string | null;
  transactions: LoyaltyTxDto[];
}

export interface WaitlistDto {
  id: number;
  showtimeId: number;
  userId: number;
  email: string;
  seatCount: number;
  status: string;
  notifiedAt: string | null;
  createdAt: string;
}

export interface MovieReviewDto {
  id: number;
  userId: number;
  username: string;
  rating: number;
  comment: string | null;
  createdAt: string | null;
}

export interface MovieReviewsSummaryDto {
  averageRating: number;
  totalReviews: number;
  items: MovieReviewDto[];
}

export interface ReviewEligibilityDto {
  canReview: boolean;
  alreadyReviewed: boolean;
  reason: string | null;
}

@Injectable({ providedIn: 'root' })
export class EngagementService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  getMyLoyalty() {
    return this.http.get<ApiRes<LoyaltySummaryDto>>(`${this.api}/loyalty/me`).pipe(map((r) => r.data));
  }

  redeemPoints(points: number, description?: string) {
    return this.http
      .post<ApiRes<LoyaltySummaryDto>>(`${this.api}/loyalty/redeem`, { points, description })
      .pipe(map((r) => r.data));
  }

  joinWaitlist(showtimeId: number, seatCount = 1) {
    return this.http
      .post<ApiRes<WaitlistDto>>(`${this.api}/waitlist/showtimes/${showtimeId}`, { seatCount })
      .pipe(map((r) => r.data));
  }

  leaveWaitlist(showtimeId: number) {
    return this.http.delete<ApiRes<void>>(`${this.api}/waitlist/showtimes/${showtimeId}`);
  }

  getMyWaitlist() {
    return this.http.get<ApiRes<WaitlistDto[]>>(`${this.api}/waitlist/me`).pipe(map((r) => r.data ?? []));
  }

  getMovieReviews(movieId: number) {
    return this.http
      .get<ApiRes<MovieReviewsSummaryDto>>(`${this.api}/movies/${movieId}/reviews`, {
        context: silent(),
      })
      .pipe(map((r) => r.data));
  }

  getReviewEligibility(movieId: number) {
    return this.http
      .get<ApiRes<ReviewEligibilityDto>>(`${this.api}/movies/${movieId}/reviews/eligibility`, {
        context: silent(),
      })
      .pipe(map((r) => r.data));
  }

  submitReview(movieId: number, rating: number, comment: string) {
    return this.http
      .post<ApiRes<MovieReviewDto>>(`${this.api}/movies/${movieId}/reviews`, { rating, comment })
      .pipe(map((r) => r.data));
  }
}
