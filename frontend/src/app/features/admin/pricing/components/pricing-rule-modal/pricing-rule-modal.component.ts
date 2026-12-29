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
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { PricingRuleDto } from '@domain/merchandising/data-access/merchandising.service';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { markFormTouched } from '@shared/utils/form-utils';

export type PricingRulePayload = Omit<PricingRuleDto, 'id'>;

@Component({
  selector: 'app-pricing-rule-modal',
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    NzFormModule,
    NzInputModule,
    NzInputNumberModule,
    NzSelectModule,
    NzSwitchModule,
    AdminDrawerShellComponent,
  ],
  templateUrl: './pricing-rule-modal.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PricingRuleModalComponent {
  readonly visible = input(false);
  readonly editingRule = input<PricingRuleDto | null>(null);
  readonly submitting = input(false);

  readonly closed = output<void>();
  readonly saved = output<PricingRulePayload>();

  private readonly fb = inject(FormBuilder);

  readonly form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(255)]],
    adjustKind: ['FIXED' as 'FIXED' | 'PERCENT', Validators.required],
    adjustValue: [20000, Validators.required],
    dayOfWeek: [null as number | null],
    specificDate: [null as string | null],
    startTime: [null as string | null],
    endTime: [null as string | null],
    priority: [100, Validators.required],
    active: [true],
  });

  constructor() {
    effect(() => {
      if (!this.visible()) return;
      const rule = this.editingRule();
      if (rule) {
        this.form.reset({ ...rule });
      } else {
        this.form.reset({
          name: '',
          adjustKind: 'FIXED',
          adjustValue: 20000,
          dayOfWeek: null,
          specificDate: null,
          startTime: null,
          endTime: null,
          priority: 100,
          active: true,
        });
      }
      this.form.markAsPristine();
    });
  }

  submit(): void {
    if (this.form.invalid) {
      markFormTouched(this.form);
      return;
    }
    const v = this.form.getRawValue();
    this.saved.emit({
      name: (v.name ?? '').trim(),
      adjustKind: v.adjustKind ?? 'FIXED',
      adjustValue: Number(v.adjustValue ?? 0),
      dayOfWeek: v.dayOfWeek || null,
      specificDate: v.specificDate || null,
      startTime: v.startTime || null,
      endTime: v.endTime || null,
      priority: Number(v.priority ?? 100),
      active: Boolean(v.active),
    });
  }
}
