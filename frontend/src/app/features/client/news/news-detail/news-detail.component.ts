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
  templateUrl: './news-detail.component.html',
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
