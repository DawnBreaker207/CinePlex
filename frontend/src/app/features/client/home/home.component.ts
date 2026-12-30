import {
  Component,
  computed,
  effect,
  inject,
  OnInit,
  signal,
  untracked,
  ChangeDetectionStrategy,
} from '@angular/core';
import { DatePipe, CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { NzLayoutModule } from 'ng-zorro-antd/layout';
import { NzGridModule } from 'ng-zorro-antd/grid';
import { NzImageService } from 'ng-zorro-antd/image';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzSkeletonModule } from 'ng-zorro-antd/skeleton';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { catchError, map, of } from 'rxjs';
import { SliderComponent } from '@features/client/home/components/slider/slider.component';
import { QuickBookingRibbonComponent } from '@features/client/home/components/quick-booking-ribbon/quick-booking-ribbon.component';
import { HomeStore } from '@features/client/home/home.store';
import { RecommendationService } from '@domain/movie/data-access/recommendation.service';
import { Movie } from '@domain/movie/models/movie.model';
import { ErrorStateComponent } from '@shared/components/error-state/error-state.component';
import { MovieItemComponent } from '@shared/components/movie-item/movie-item.component';
import { VoucherService } from '@domain/voucher/data-access/voucher.service';
import { Voucher } from '@domain/voucher/models/voucher.model';
import { ArticleService } from '@domain/article/data-access/article.service';
import { Article, ArticleStatus } from '@domain/article/models/article.model';

@Component({
  selector: 'app-client',
  imports: [
    RouterLink,
    DatePipe,
    CurrencyPipe,
    NzLayoutModule,
    NzGridModule,
    NzButtonModule,
    NzAlertModule,
    NzSkeletonModule,
    NzModalModule,
    NzIconModule,
    SliderComponent,
    QuickBookingRibbonComponent,
    TranslatePipe,
    MovieItemComponent,
    ErrorStateComponent,
  ],
  providers: [NzImageService, HomeStore],
  templateUrl: './home.component.html',
  styleUrl: './home.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HomeComponent implements OnInit {
  readonly homeStore = inject(HomeStore);
  private readonly recommendations = inject(RecommendationService);
  private readonly voucherService = inject(VoucherService);
  private readonly articleService = inject(ArticleService);

  readonly activeTab = signal<'now' | 'soon'>('now');

  readonly suggested = rxResource<Movie[], []>({
    stream: () => this.recommendations.recommend(8).pipe(catchError(() => of([]))),
  });

  readonly featuredVouchers = rxResource<Voucher[], []>({
    stream: () =>
      this.voucherService.getAll({ page: 0, size: 3 }).pipe(
        map((page) => (page?.content ?? []).filter((v) => v.isActive).slice(0, 3)),
        catchError(() => of([])),
      ),
  });

  readonly latestArticles = rxResource<Article[], []>({
    stream: () =>
      this.articleService.getAll({ page: 0, size: 6 }).pipe(
        map((page) =>
          (page?.content ?? [])
            .filter((a) => a.status === ArticleStatus.PUBLISHED)
            .slice(0, 3),
        ),
        catchError(() => of([])),
      ),
  });

  /** Deduplicated recommendations: never repeat movies already visible in Now Showing */
  readonly uniqueSuggested = computed(() => {
    const shownIds = new Set(this.homeStore.nowShowing().map((m) => m.id));
    return (this.suggested.value() ?? []).filter((m) => !shownIds.has(m.id)).slice(0, 4);
  });

  constructor() {
    effect(() => {
      if (this.homeStore.theaters().length > 0) {
        untracked(() => this.homeStore.initData());
      }
    });
  }

  ngOnInit(): void {
    this.homeStore.initData();
  }

  reload(): void {
    this.homeStore.clearError();
    this.homeStore.initData();
  }

  onSelectedMovie(movieId: number): void {
    this.homeStore.handleMovieSelection(movieId);
  }

  setActiveTab(tab: 'now' | 'soon'): void {
    this.activeTab.set(tab);
  }

  articleImage(article: Article, idx = 0): string {
    const fallbacks = [
      'assets/posters/backdrop-1.jpg',
      'assets/posters/backdrop-2.jpg',
      'assets/posters/backdrop-3.jpg',
    ];
    return article.thumbnail || fallbacks[idx % fallbacks.length];
  }

  categoryLabel(type: Article['type'] | string): string {
    if (type === 'PROMOTION') return 'Khuyến mãi';
    if (type === 'NEWS') return 'Tin tức';
    return 'Cập nhật';
  }
}
