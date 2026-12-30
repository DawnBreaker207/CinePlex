import {
  Component,
  computed,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { DatePipe, CurrencyPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { NzSkeletonModule } from 'ng-zorro-antd/skeleton';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzInputModule } from 'ng-zorro-antd/input';
import { ArticleService } from '@domain/article/data-access/article.service';
import { Article, ArticleStatus, ArticleType } from '@domain/article/models/article.model';
import { VoucherService } from '@domain/voucher/data-access/voucher.service';
import { VoucherStore } from '@domain/voucher/data-access/voucher.store';
import { Voucher } from '@domain/voucher/models/voucher.model';
import { CampaignDto, MerchandisingService } from '@domain/merchandising/data-access/merchandising.service';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '@core/auth/auth.service';
import { Router, RouterLink } from '@angular/router';
import { ErrorStateComponent } from '@shared/components/error-state/error-state.component';
import { finalize } from 'rxjs';

const FALLBACK_BACKDROPS = [
  'assets/posters/backdrop-1.jpg',
  'assets/posters/backdrop-2.jpg',
  'assets/posters/backdrop-3.jpg',
  'assets/posters/backdrop-4.jpg',
  'assets/posters/backdrop-5.jpg',
  'assets/posters/backdrop-6.jpg',
];

@Component({
  selector: 'app-news',
  imports: [
    DatePipe,
    CurrencyPipe,
    FormsModule,
    RouterLink,
    NzEmptyModule,
    NzSkeletonModule,
    NzIconModule,
    NzInputModule,
    TranslatePipe,
    ErrorStateComponent,
  ],
  templateUrl: './news.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NewsComponent implements OnInit {
  private articleService = inject(ArticleService);
  private voucherService = inject(VoucherService);
  private merchandisingService = inject(MerchandisingService);
  readonly voucherStore = inject(VoucherStore);
  private authService = inject(AuthService);
  private router = inject(Router);

  readonly articles = signal<Article[]>([]);
  readonly vouchers = signal<Voucher[]>([]);
  readonly activeCampaigns = signal<CampaignDto[]>([]);
  readonly loading = signal(false);
  readonly articlesError = signal(false);
  readonly selectedCategory = signal<'ALL' | ArticleType>('ALL');
  readonly search = signal('');

  readonly ArticleType = ArticleType;

  readonly published = computed(() =>
    this.articles().filter((a) => a.status === ArticleStatus.PUBLISHED),
  );

  readonly featured = computed(() => {
    if (this.selectedCategory() !== 'ALL' || this.search().trim()) return null;
    return this.published()[0] ?? null;
  });

  readonly filteredArticles = computed(() => {
    const cat = this.selectedCategory();
    const kw = this.search().trim().toLowerCase();
    const featId = this.featured()?.id;
    return this.published().filter((a) => {
      if (featId && a.id === featId) return false;
      if (cat !== 'ALL' && a.type !== cat) return false;
      if (!kw) return true;
      return (
        a.title.toLowerCase().includes(kw) ||
        (a.summary ?? '').toLowerCase().includes(kw)
      );
    });
  });

  ngOnInit() {
    this.loadArticles();
    this.voucherService.getAll({ page: 0, size: 20 }).subscribe({
      next: (page) =>
        this.vouchers.set((page.content ?? []).filter((v) => v.isActive)),
      error: () => this.vouchers.set([]),
    });
    this.merchandisingService.listPublicCampaigns().subscribe({
      next: (list) => this.activeCampaigns.set(list),
      error: () => this.activeCampaigns.set([]),
    });
  }

  loadArticles() {
    this.loading.set(true);
    this.articlesError.set(false);
    this.articleService
      .getAll({ page: 0, size: 20 })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (page) => this.articles.set(page.content ?? []),
        error: () => {
          this.articles.set([]);
          this.articlesError.set(true);
        },
      });
  }

  articleImage(article: Article, idx = 0): string {
    return article.thumbnail || FALLBACK_BACKDROPS[idx % FALLBACK_BACKDROPS.length];
  }

  voucherImage(idx = 0): string {
    return FALLBACK_BACKDROPS[(idx + 2) % FALLBACK_BACKDROPS.length];
  }

  readingMinutes(article: Article): number {
    const text = `${article.summary ?? ''} ${article.content ?? ''}`.replace(/<[^>]+>/g, ' ').trim();
    const words = text ? text.split(/\s+/).length : 0;
    return Math.max(1, Math.round(words / 180));
  }

  categoryLabel(type: ArticleType | string): string {
    if (type === ArticleType.PROMOTION) return 'Khuyến mãi';
    if (type === ArticleType.NEWS) return 'Tin tức';
    return 'Cập nhật';
  }

  selectCategory(cat: 'ALL' | ArticleType) {
    this.selectedCategory.set(cat);
  }

  resetFilters() {
    this.selectedCategory.set('ALL');
    this.search.set('');
  }

  claim(code: string) {
    if (!this.authService.isAuthenticated()) {
      this.router.navigate(['/login'], { queryParams: { returnUrl: '/news' } });
      return;
    }
    // Success toast fires inside the store on real success only.
    this.voucherStore.claimVoucher(code);
  }
}
