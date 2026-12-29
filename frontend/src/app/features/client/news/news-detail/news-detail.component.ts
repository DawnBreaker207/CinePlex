import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  SecurityContext,
  signal,
} from '@angular/core';
import { DatePipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzSkeletonModule } from 'ng-zorro-antd/skeleton';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { ArticleService } from '@domain/article/data-access/article.service';
import { Article, ArticleStatus, ArticleType } from '@domain/article/models/article.model';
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
  selector: 'app-news-detail',
  imports: [RouterLink, DatePipe, NzIconModule, NzSkeletonModule, NzEmptyModule, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="mx-auto w-full max-w-5xl px-4 pb-20 pt-8 sm:px-6 lg:px-8 text-[var(--color-surface)]">
      <!-- Breadcrumb -->
      <nav class="mb-6" aria-label="Điều hướng">
        <a
          routerLink="/news"
          class="inline-flex items-center gap-2 text-sm font-semibold text-primary hover:underline"
        >
          <nz-icon nzType="arrow-left" aria-hidden="true" />
          <span>{{ 'news.back' | translate }}</span>
        </a>
      </nav>

      @if (loading()) {
        <div class="space-y-6">
          <div class="h-8 w-3/4 rounded-xl bg-[var(--color-surface-elevated)] animate-pulse"></div>
          <div class="aspect-[16/9] w-full rounded-2xl bg-[var(--color-surface-elevated)] animate-pulse"></div>
          <nz-skeleton [nzActive]="true" [nzParagraph]="{ rows: 5 }" class="block" />
        </div>
      } @else {
        @if (article(); as art) {
        <article class="space-y-8">
          <!-- Editorial Header -->
          <header class="space-y-4 border-b border-[var(--color-border)] pb-7">
            <div class="flex flex-wrap items-center gap-2.5 text-xs text-[var(--color-muted)] tabular-nums">
              <span class="px-3 py-1 rounded-full bg-primary/12 text-primary font-semibold">
                {{ categoryLabel(art.type) }}
              </span>
              <span>•</span>
              <span class="inline-flex items-center gap-1">
                <nz-icon nzType="calendar" aria-hidden="true" />
                {{ art.createdAt | date: 'dd/MM/yyyy' }}
              </span>
              <span>•</span>
              <span class="inline-flex items-center gap-1">
                <nz-icon nzType="clock-circle" aria-hidden="true" />
                {{ readingMinutes(art) }} {{ 'news.minRead' | translate }}
              </span>
              <span>•</span>
              <span>{{ art.views }} {{ 'news.views' | translate }}</span>
            </div>

            <h1 class="text-2xl sm:text-4xl font-bold tracking-[-0.03em] leading-[1.15] text-[var(--color-surface)] m-0">
              {{ art.title }}
            </h1>

            @if (art.summary) {
              <p class="text-base sm:text-lg text-[var(--color-text-secondary)] leading-relaxed m-0">
                {{ art.summary }}
              </p>
            }

            @if (art.author) {
              <p class="text-xs font-medium text-[var(--color-muted)] m-0 pt-1">
                {{ 'news.postedBy' | translate }} <strong class="text-[var(--color-surface)]">{{ art.author }}</strong>
              </p>
            }
          </header>

          <!-- Featured Banner Image -->
          <div class="overflow-hidden rounded-2xl bg-[#0a0a0c] shadow-[0_14px_40px_rgba(17,17,21,0.10)] dark:shadow-[0_18px_48px_rgba(0,0,0,0.55)]">
            <img
              [src]="articleImage(art, 0)"
              [alt]="art.title"
              loading="eager"
              class="block w-full max-h-[480px] object-cover object-center"
            />
          </div>

          <!-- Rich Content -->
          <div
            class="prose-cinema text-sm sm:text-base text-[var(--color-surface)] leading-[1.8] space-y-4"
            [innerHTML]="safeContent()"
          ></div>

          <!-- Action Footer -->
          <footer class="pt-8 border-t border-[var(--color-border)] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <p class="text-xs text-[var(--color-muted)] m-0">
              {{ 'news.policyNote' | translate }}
            </p>
            <div class="flex flex-wrap items-center gap-3">
              <a
                routerLink="/showtimes"
                class="h-11 px-6 rounded-full bg-primary hover:bg-primary-dark text-white text-sm font-semibold inline-flex items-center gap-2 transition-colors"
              >
                <span>{{ 'news.bookNow' | translate }}</span>
                <nz-icon nzType="arrow-right" class="text-xs" aria-hidden="true" />
              </a>
              <a
                routerLink="/news"
                class="h-11 px-5 rounded-full bg-[var(--color-surface-elevated)] hover:bg-[var(--color-card-hover)] text-[var(--color-surface)] text-sm font-semibold inline-flex items-center transition-colors"
              >
                {{ 'news.backToList' | translate }}
              </a>
            </div>
          </footer>
        </article>

        <!-- Related Articles -->
        @if (related().length > 0) {
          <section class="mt-16 pt-10 border-t border-[var(--color-border)] space-y-6">
            <h2 class="text-xl sm:text-2xl font-bold tracking-[-0.02em] text-[var(--color-surface)] m-0">
              {{ 'news.related' | translate }}
            </h2>
            <div class="grid grid-cols-1 md:grid-cols-3 gap-6">
              @for (item of related(); track item.id; let idx = $index) {
                <a
                  [routerLink]="['/news', item.id]"
                  class="group rounded-2xl bg-[var(--color-surface-elevated)]/75 hover:bg-[var(--color-surface-elevated)] overflow-hidden transition-all duration-250 hover:-translate-y-0.5 flex flex-col justify-between"
                >
                  <div>
                    <div class="relative aspect-[16/10] overflow-hidden bg-[#0a0a0c]">
                      <img
                        [src]="articleImage(item, idx + 1)"
                        [alt]="item.title"
                        loading="lazy"
                        class="w-full h-full object-cover group-hover:scale-[1.05] transition-transform duration-500"
                      />
                      <span class="absolute top-3 left-3 px-2.5 py-0.5 rounded-full bg-black/70 backdrop-blur-sm text-white text-xs font-bold">
                        {{ categoryLabel(item.type) }}
                      </span>
                    </div>
                    <div class="p-4 space-y-1.5">
                      <span class="text-xs text-[var(--color-muted)] tabular-nums">{{ item.createdAt | date: 'dd/MM/yyyy' }}</span>
                      <h3 class="text-sm font-bold text-[var(--color-surface)] group-hover:text-primary line-clamp-2 m-0 leading-snug transition-colors">
                        {{ item.title }}
                      </h3>
                    </div>
                  </div>
                </a>
              }
            </div>
          </section>
        }
        } @else {
          <div class="py-20 text-center space-y-5">
            <nz-empty [nzNotFoundContent]="(error() ? 'news.loadError' : 'news.notFound') | translate" />
            <a
              routerLink="/news"
              class="h-11 px-7 rounded-full bg-primary hover:bg-primary-dark text-white text-sm font-semibold inline-flex items-center transition-colors"
            >
              {{ 'news.backToList' | translate }}
            </a>
          </div>
        }
      }
    </div>
  `,
})
export class NewsDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly articleService = inject(ArticleService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly translate = inject(TranslateService);

  readonly loading = signal(true);
  readonly error = signal(false);
  readonly article = signal<Article | null>(null);
  readonly allPublished = signal<Article[]>([]);

  readonly related = computed(() => {
    const currentId = this.article()?.id;
    return this.allPublished()
      .filter((a) => a.id !== currentId)
      .slice(0, 3);
  });

  readonly safeContent = computed<SafeHtml>(() => {
    const raw = this.article()?.content ?? '';
    return this.sanitizer.sanitize(SecurityContext.HTML, raw) ?? '';
  });

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const id = Number(params.get('id'));
      if (!Number.isFinite(id) || id <= 0) {
        this.article.set(null);
        this.loading.set(false);
        return;
      }
      this.load(id);
    });
  }

  private load(id: number): void {
    this.loading.set(true);
    this.error.set(false);
    this.articleService
      .getOne(id)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (art) => this.article.set(art ?? null),
        error: () => {
          this.article.set(null);
          this.error.set(true);
        },
      });

    this.articleService.getAll({ page: 0, size: 6 }).subscribe({
      next: (page) =>
        this.allPublished.set(
          (page?.content ?? []).filter((a) => a.status === ArticleStatus.PUBLISHED),
        ),
      error: () => undefined,
    });
  }

  articleImage(article: Article, idx = 0): string {
    return article.thumbnail || FALLBACK_BACKDROPS[idx % FALLBACK_BACKDROPS.length];
  }

  readingMinutes(article: Article): number {
    const text = `${article.summary ?? ''} ${article.content ?? ''}`.replace(/<[^>]+>/g, ' ').trim();
    const words = text ? text.split(/\s+/).length : 0;
    return Math.max(1, Math.round(words / 180));
  }

  categoryLabel(type: ArticleType | string): string {
    if (type === ArticleType.PROMOTION) return this.translate.instant('news.catPromotion');
    if (type === ArticleType.NEWS) return this.translate.instant('news.catNews');
    return this.translate.instant('news.catUpdate');
  }
}
