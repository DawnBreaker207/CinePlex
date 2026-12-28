import {
  Component,
  effect,
  inject,
  Injector,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import {
  FormControl,
  FormGroup,
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { NzModalRef } from 'ng-zorro-antd/modal';
import { NzInputDirective } from 'ng-zorro-antd/input';
import { NzColDirective, NzRowDirective } from 'ng-zorro-antd/grid';
import {
  NzFormControlComponent,
  NzFormDirective,
  NzFormLabelComponent,
} from 'ng-zorro-antd/form';
import { NzOptionComponent, NzSelectComponent } from 'ng-zorro-antd/select';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { Theater, TheaterRequest } from '@domain/theater/models/theater.model';
import { TranslatePipe } from '@ngx-translate/core';
import {
  disableForm,
  markFormTouched,
  watchSaveState,
} from '@shared/utils/form-utils';

@Component({
  selector: 'app-theater-form',
  imports: [
    FormsModule,
    NzColDirective,
    NzFormControlComponent,
    NzFormDirective,
    NzFormLabelComponent,
    NzInputDirective,
    NzRowDirective,
    ReactiveFormsModule,
    NzOptionComponent,
    NzSelectComponent,
    TranslatePipe,
  ],
  templateUrl: './theater-form.component.html',
  styleUrl: './theater-form.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormTheaterComponent implements OnInit {
  readonly submitting = signal(false);
  mode: 'add' | 'edit' | 'view' = 'add';
  theaterId!: number;
  form!: FormGroup<{
    id: FormControl<string>;
    name: FormControl<string>;
    location: FormControl<string>;
    capacity: FormControl<number | null>;
  }>;
  private fb = inject(NonNullableFormBuilder);
  private modelRef = inject(NzModalRef);
  private theaterStore = inject(TheaterStore);
  private injector = inject(Injector);

  private initialForm: unknown = null;
  private patched = false;

  ngOnInit() {
    this.initForm();

    const { mode, id } = this.modelRef.getConfig().nzData;

    this.mode = mode;
    this.theaterId = id;

    watchSaveState(
      this.injector,
      this.theaterStore.saving,
      this.theaterStore.error,
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
        this.modelRef.close();
      },
      (error) => {
        if (!this.submitting()) return;
        this.submitting.set(false);
        console.error('Save theater failed', error);
      },
    );

    if (this.mode !== 'add' && this.theaterId) {
      this.theaterStore.loadTheater(this.theaterId as number);
      effect(
        () => {
          const theater = this.theaterStore.selectedTheater();
          if (theater && theater.id === this.theaterId && !this.patched) {
            this.patched = true;
            this.patchFormValue(theater);
            this.initialForm = this.form.value;
            if (this.mode === 'view') {
              disableForm(this.form);
            }
          }
        },
        { injector: this.injector },
      );
    }
  }

  initForm() {
    this.form = this.fb.group({
      id: [''],
      name: ['', Validators.required],
      location: ['', Validators.required],
      capacity: [
        null as number | null,
        [Validators.required, Validators.min(1)],
      ],
    });
  }

  private patchFormValue(theater: Theater) {
    this.form.patchValue({
      name: theater.name,
      location: theater.location,
      capacity: theater.capacity,
    });
  }

  hasData(): boolean {
    return Object.values(this.form.value).some(
      (v) => v !== null && v !== '' && !(Array.isArray(v) && v.length === 0),
    );
  }

  submit() {
    if (!this.form.valid || this.submitting()) {
      markFormTouched(this.form);
      return;
    }

    this.submitting.set(true);
    const theaterData = this.form.getRawValue() as TheaterRequest;
    if (this.mode === 'edit') {
      this.theaterStore.updateTheater({
        id: this.theaterId as number,
        theater: theaterData as Theater,
      });
    } else if (this.mode === 'add') {
      this.theaterStore.createTheater(theaterData);
    }
  }
}
