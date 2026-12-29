import {
  Component,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule } from '@angular/common';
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
import { NzUploadModule } from 'ng-zorro-antd/upload';
import { NzIconModule } from 'ng-zorro-antd/icon';
import {
  Article,
  ArticleStatus,
  ArticleType,
} from '@domain/article/models/article.model';
import { TranslatePipe } from '@ngx-translate/core';
import { quillConfig } from '@core/config/quill.config';
import { UploadService } from '@core/services/upload/upload.service';
import { NZ_DRAWER_DATA, NzDrawerRef } from 'ng-zorro-antd/drawer';
import { ArticleStore } from '@domain/article/data-access/article.store';
import { FormDraftService } from '@core/services/form-draft/form-draft.service';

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
    NzUploadModule,
    NzIconModule,
    TranslatePipe,
  ],
  templateUrl: './article-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ArticleFormComponent implements OnInit {
  protected readonly quillConfig = quillConfig;
  private drawerRef = inject(NzDrawerRef);
  private articleStore = inject(ArticleStore);
  private uploadService = inject(UploadService);
  private formDraftService = inject(FormDraftService);
  readonly nzData = inject<{ article: Article | null; isEditMode: boolean }>(
    NZ_DRAWER_DATA,
  );
  protected readonly ArticleType = ArticleType;
  protected readonly ArticleStatus = ArticleStatus;
  isLoading = this.articleStore.saving;
  readonly uploading = signal(false);
  form!: FormGroup<{
    title: FormControl<string>;
    thumbnail: FormControl<string>;
    summary: FormControl<string>;
    content: FormControl<string>;
    type: FormControl<ArticleType>;
    status: FormControl<ArticleStatus>;
  }>;
  private fb = inject(NonNullableFormBuilder);

  ngOnInit() {
    this.ensureQuillStyles();
    this.initForm(this.nzData.article);
    if (!this.nzData.isEditMode) {
      const draft = this.formDraftService.restore<Partial<Article>>('admin_article_new');
      if (draft) {
        this.form.patchValue({
          title: draft.title,
          thumbnail: draft.thumbnail,
          summary: draft.summary,
          content: draft.content,
          type: draft.type,
          status: draft.status,
        });
      }
      this.formDraftService.watch('admin_article_new', this.form);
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
  close() {
    this.drawerRef.close();
  }

  onThumbnailFile(event: Event) {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    this.uploading.set(true);
    this.uploadService.uploadAssets(file).subscribe({
      next: (url) => {
        this.form.controls.thumbnail.setValue(url);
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
    if (this.nzData.isEditMode && this.nzData.article) {
      this.articleStore.updateArticle({
        id: this.nzData.article.id,
        article: formData,
      });
    } else {
      this.articleStore.createArticle(formData);
      this.formDraftService.clear('admin_article_new');
    }
    this.close();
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
