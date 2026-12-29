import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  output,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import {
  AdminComboDto,
  AdminComboPayload,
} from '@domain/reservation/data-access/counter-ops.service';
import { PreventDoubleClickDirective } from '@shared/directives/prevent-double-click.directive';
import { markFormTouched } from '@shared/utils/form-utils';

@Component({
  selector: 'app-combo-form-modal',
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    NzButtonModule,
    NzInputModule,
    NzInputNumberModule,
    NzModalModule,
    NzSwitchModule,
    PreventDoubleClickDirective,
  ],
  templateUrl: './combo-form-modal.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ComboFormModalComponent {
  readonly visible = input(false);
  readonly editingItem = input<AdminComboDto | null>(null);
  readonly defaultSortOrder = input(0);
  readonly submitting = input(false);

  readonly closed = output<void>();
  readonly saved = output<AdminComboPayload>();

  private readonly fb = inject(FormBuilder);

  readonly form = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.maxLength(40)]],
    name: ['', [Validators.required, Validators.maxLength(120)]],
    description: [''],
    price: [79000, [Validators.required, Validators.min(1000)]],
    sortOrder: [0, [Validators.min(0), Validators.max(9999)]],
    isActive: [true],
  });

  constructor() {
    effect(() => {
      if (!this.visible()) return;
      const item = this.editingItem();
      if (item) {
        this.form.reset({
          code: item.code,
          name: item.name,
          description: item.description ?? '',
          price: Number(item.price),
          sortOrder: item.sortOrder,
          isActive: item.isActive,
        });
      } else {
        this.form.reset({
          code: '',
          name: '',
          description: '',
          price: 79000,
          sortOrder: this.defaultSortOrder(),
          isActive: true,
        });
      }
    });
  }

  submit(): void {
    if (this.form.invalid) {
      markFormTouched(this.form);
      return;
    }
    const v = this.form.getRawValue();
    this.saved.emit({
      code: v.code.trim().toUpperCase(),
      name: v.name.trim(),
      description: v.description.trim() || null,
      price: Number(v.price),
      sortOrder: Number(v.sortOrder) || 0,
      isActive: v.isActive,
    });
  }
}
