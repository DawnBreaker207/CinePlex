import { Component, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { Router } from '@angular/router';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzTableModule, NzTableQueryParams } from 'ng-zorro-antd/table';
import { NzTooltipModule } from 'ng-zorro-antd/tooltip';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { DatePipe } from '@angular/common';
import { NzPopconfirmModule } from 'ng-zorro-antd/popconfirm';
import { FormsModule } from '@angular/forms';
import { LucideAngularModule } from 'lucide-angular';
import { Article } from '@domain/article/models/article.model';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES } from '@core/constants/enum';
import { TranslatePipe } from '@ngx-translate/core';
import { HEADER_COLUMNS } from '@core/constants/column';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { ArticleStore } from '@domain/article/data-access/article.store';
import { LoadingComponent } from '@shared/components/loading/loading.component';

@Component({
  selector: 'app-article',
  imports: [
    NzButtonModule,
    LucideAngularModule,
    NzTableModule,
    NzTooltipModule,
    NzTagModule,
    DatePipe,
    FormsModule,
    NzPopconfirmModule,
    NzAlertModule,
    LoadingComponent,
    TranslatePipe,
  ],
  templateUrl: './article.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ArticleComponent {
  readonly articleStore = inject(ArticleStore);
  private authService = inject(AuthService);
  private router = inject(Router);

  readonly canPublishOrDelete = computed(() => this.authService.hasAnyRole([...MANAGER_ROLES]));

  headerColumn = HEADER_COLUMNS.ARTICLE;
  pageIndex = 1;
  pageSize = 10;

  readonly statusFilter = signal<'ALL' | 'PUBLISHED' | 'DRAFT'>('ALL');
  readonly publishedCount = computed(() => this.articleStore.articles().filter((a) => a.status === 'PUBLISHED').length);
  readonly draftCount = computed(() => this.articleStore.articles().filter((a) => a.status !== 'PUBLISHED').length);
  readonly visibleArticles = computed(() => {
    const f = this.statusFilter();
    if (f === 'PUBLISHED') return this.articleStore.articles().filter((a) => a.status === 'PUBLISHED');
    if (f === 'DRAFT') return this.articleStore.articles().filter((a) => a.status !== 'PUBLISHED');
    return this.articleStore.articles();
  });

  openEditor(article?: Article) {
    if (article) {
      void this.router.navigate(['/admin/article', article.id]);
      return;
    }
    void this.router.navigate(['/admin/article/new']);
  }

  deleteArticle(id: number) {
    this.articleStore.deleteArticle(id);
  }

  loadArticles() {
    this.articleStore.loadArticles({ page: this.pageIndex - 1, size: this.pageSize });
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    const { pageIndex, pageSize } = params;
    this.pageIndex = pageIndex;
    this.pageSize = pageSize;
    this.loadArticles();
  }
}
