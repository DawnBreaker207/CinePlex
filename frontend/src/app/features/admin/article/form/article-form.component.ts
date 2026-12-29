import {
  Component,
  computed,
  effect,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import {
  FormControl,
  FormGroup,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { QuillEditorComponent } from 'ngx-quill';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzModalService } from 'ng-zorro-antd/modal';
import { LucideAngularModule } from 'lucide-angular';
import {
  Article,
  ArticleStatus,
  ArticleType,
} from '@domain/article/models/article.model';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { quillConfig } from '@core/config/quill.config';
import { UploadService } from '@core/services/io/upload.service';
import { ArticleStore } from '@domain/article/data-access/article.store';
import { FormDraftService } from '@core/services/browser/form-draft.service';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES } from '@core/constants/enum';
import { confirmDiscardChanges } from '@shared/utils/confirm-discard';

@Component({
  selector: 'app-form',
  imports: [
    CommonModule,
    ReactiveFormsModule,
    QuillEditorComponent,
    NzFormModule,
    NzInputModule,
    NzButtonModule,
    NzSelectModule,
    LucideAngularModule,
    TranslatePipe,
  ],
  providers: [NzModalService],
  templateUrl: './article-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(keydown)': 'onKeyDown($event)',
  },
})
export class ArticleFormComponent implements OnInit {
  protected readonly quillConfig = quillConfig;
  private articleStore = inject(ArticleStore);
  private uploadService = inject(UploadService);
  private formDraftService = inject(FormDraftService);
  private authService = inject(AuthService);
  private modalService = inject(NzModalService);

  readonly canPublish = computed(() => this.authService.hasAnyRole([...MANAGER_ROLES]));
  private translate = inject(TranslateService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private fb = inject(NonNullableFormBuilder);

  protected readonly ArticleType = ArticleType;
  protected readonly ArticleStatus = ArticleStatus;
  readonly isLoading = this.articleStore.saving;
  readonly uploading = signal(false);

  isEditMode = false;
  articleId: number | null = null;
  private patched = false;

  form!: FormGroup<{
    title: FormControl<string>;
    thumbnail: FormControl<string>;
    summary: FormControl<string>;
    content: FormControl<string>;
    type: FormControl<ArticleType>;
    status: FormControl<ArticleStatus>;
  }>;

  constructor() {
    effect(() => {
      if (!this.isEditMode || !this.articleId || this.patched) return;
      const found = this.articleStore.articles().find((a) => a.id === this.articleId);
      if (found) {
        this.patched = true;
        this.patchForm(found);
      }
    });
  }

  ngOnInit() {
    this.ensureQuillStyles();
    this.initForm(null);

    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      this.isEditMode = true;
      this.articleId = Number(idParam);
      if (this.articleStore.articles().length === 0) {
        this.articleStore.loadArticles({ page: 0, size: 50 });
      }
    } else {
      const draft = this.formDraftService.restore<Partial<Article>>('admin_article_new');
      if (draft) {
        this.form.patchValue({
          title: draft.title ?? '',
          thumbnail: draft.thumbnail ?? '',
          summary: draft.summary ?? '',
          content: draft.content ?? '',
          type: draft.type ?? ArticleType.UNKNOWN,
          status: draft.status ?? ArticleStatus.DRAFT,
        });
      }
      this.formDraftService.watch('admin_article_new', this.form);
    }
  }

  onKeyDown(event: KeyboardEvent): void {
    if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
      event.preventDefault();
      this.submit();
    }
  }

  initForm(data: Article | null) {
    this.form = this.fb.group({
      title: [data?.title || '', [Validators.required]],
      thumbnail: [data?.thumbnail || '', [Validators.required]],
      summary: [data?.summary || '', [Validators.required]],
      content: [data?.content || '', [Validators.required]],
      type: [data?.type ?? ArticleType.UNKNOWN],
      status: [data?.status ?? ArticleStatus.DRAFT],
    });
  }

  private patchForm(data: Article) {
    this.form.patchValue({
      title: data.title,
      thumbnail: data.thumbnail,
      summary: data.summary,
      content: data.content,
      type: data.type,
      status: data.status,
    });
    this.form.markAsPristine();
  }

  goBack() {
    if (this.form.dirty) {
      confirmDiscardChanges(this.modalService, this.translate, () => {
        void this.router.navigate(['/admin/article']);
      });
      return;
    }
    void this.router.navigate(['/admin/article']);
  }

  onThumbnailFile(event: Event) {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    this.uploading.set(true);
    this.uploadService.uploadAssets(file).subscribe({
      next: (url) => {
        this.form.controls.thumbnail.setValue(url);
        this.form.markAsDirty();
        this.uploading.set(false);
      },
      error: () => this.uploading.set(false),
    });
  }

  submit() {
    if (this.form.invalid) {
      Object.values(this.form.controls).forEach((control) => {
        if (control.invalid) {
          control.markAsDirty();
          control.updateValueAndValidity({ onlySelf: true });
        }
      });
      return;
    }

    const formData = this.form.getRawValue();
    if (!this.canPublish()) {
      formData.status = ArticleStatus.DRAFT;
    }
    if (this.isEditMode && this.articleId) {
      this.articleStore.updateArticle({ id: this.articleId, article: formData });
    } else {
      this.articleStore.createArticle(formData);
      this.formDraftService.clear('admin_article_new');
    }
    this.form.markAsPristine();
    void this.router.navigate(['/admin/article']);
  }

  private ensureQuillStyles(): void {
    if (typeof document === 'undefined') return;
    if (document.getElementById('cp-quill-css')) return;
    const link = document.createElement('link');
    link.id = 'cp-quill-css';
    link.rel = 'stylesheet';
    link.href = 'quill-snow.css';
    document.head.appendChild(link);
  }
}
