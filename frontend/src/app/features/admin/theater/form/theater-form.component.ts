import {
  Component,
  effect,
  inject,
  Injector,
  input,
  OnInit,
  output,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DestroyRef } from '@angular/core';
import {
  FormControl,
  FormGroup,
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputDirective } from 'ng-zorro-antd/input';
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
    NzFormModule,
    NzInputDirective,
    ReactiveFormsModule,
    NzOptionComponent,
    NzSelectComponent,
    TranslatePipe,
  ],
  templateUrl: './theater-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormTheaterComponent implements OnInit {
  readonly submitting = signal(false);
  readonly mode = input<'add' | 'edit' | 'view'>('add');
  readonly theaterId = input<number | null>(null);
  readonly active = input<boolean>(true);

  readonly saved = output<void>();
  readonly dirtyChange = output<boolean>();

  form!: FormGroup<{
    id: FormControl<string>;
    name: FormControl<string>;
    location: FormControl<string>;
    capacity: FormControl<number | null>;
  }>;

  private fb = inject(NonNullableFormBuilder);
  private theaterStore = inject(TheaterStore);
  private injector = inject(Injector);
  private destroyRef = inject(DestroyRef);
  private patchedId: number | null = null;

  ngOnInit() {
    this.initForm();

    watchSaveState(
      this.injector,
      this.theaterStore.saving,
      this.theaterStore.error,
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.saved.emit();
      },
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
      },
    );

    effect(
      () => {
        if (!this.active()) return;
        const mode = this.mode();
        const id = this.theaterId();
        this.form.enable({ emitEvent: false });
        if (mode === 'add') {
          this.patchedId = null;
          this.form.reset({ id: '', name: '', location: '', capacity: null }, { emitEvent: false });
          this.form.markAsPristine();
          this.dirtyChange.emit(false);
        } else if (id) {
          this.theaterStore.loadTheater(id);
        }
      },
      { injector: this.injector },
    );

    effect(
      () => {
        const mode = this.mode();
        const id = this.theaterId();
        const theater = this.theaterStore.selectedTheater();
        if (mode !== 'add' && id && theater && theater.id === id && this.patchedId !== id) {
          this.patchedId = id;
          this.patchFormValue(theater);
          this.form.markAsPristine();
          this.dirtyChange.emit(false);
          if (mode === 'view') {
            disableForm(this.form);
          }
        }
      },
      { injector: this.injector },
    );
  }

  initForm() {
    this.form = this.fb.group({
      id: [''],
      name: ['', Validators.required],
      location: ['', Validators.required],
      capacity: [null as number | null, [Validators.required, Validators.min(1)]],
    });
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.form.dirty) this.dirtyChange.emit(true);
    });
  }

  private patchFormValue(theater: Theater) {
    this.form.patchValue({
      name: theater.name,
      location: theater.location,
      capacity: theater.capacity,
    });
  }

  submit() {
    if (this.mode() === 'view') return;
    if (!this.form.valid || this.submitting()) {
      markFormTouched(this.form);
      return;
    }

    this.submitting.set(true);
    const theaterData = this.form.getRawValue() as TheaterRequest;
    const id = this.theaterId();
    if (this.mode() === 'edit' && id) {
      this.theaterStore.updateTheater({ id, theater: theaterData as Theater });
    } else if (this.mode() === 'add') {
      this.theaterStore.createTheater(theaterData);
    }
  }
}
