import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  OnInit,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { VoucherStore } from '@domain/voucher/data-access/voucher.store';
import {
  DiscountType,
  Voucher,
  VoucherCategory,
  VoucherRequest,
  VoucherStatus,
} from '@domain/voucher/models/voucher.model';
import { Mode } from '@core/constants/enum';
import { NzFormModule } from 'ng-zorro-antd/form';
import { TranslatePipe } from '@ngx-translate/core';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzDatePickerModule } from 'ng-zorro-antd/date-picker';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { VoucherStatusPipe } from '@shared/pipes/voucher-status.pipe';

@Component({
  selector: 'app-voucher-form',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    NzFormModule,
    TranslatePipe,
    NzInputModule,
    NzDatePickerModule,
    NzSelectModule,
    NzInputNumberModule,
    VoucherStatusPipe,
  ],
  templateUrl: './voucher-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormVoucherComponent implements OnInit {
  private fb = inject(NonNullableFormBuilder);
  private destroyRef = inject(DestroyRef);
  readonly voucherStore = inject(VoucherStore);

  readonly mode = input<Mode>('add');
  readonly voucherId = input<number | null>(null);
  readonly active = input<boolean>(true);

  readonly saved = output<void>();
  readonly dirtyChange = output<boolean>();

  form!: FormGroup<{
    name: FormControl<string>;
    code: FormControl<string>;
    rangeDate: FormControl<Date[]>;
    category: FormControl<VoucherCategory>;
    quantityTotal: FormControl<number>;
    discountType: FormControl<DiscountType>;
    discountValue: FormControl<number>;
    maxDiscountAmount: FormControl<number>;
    minOrderValue: FormControl<number>;
    conditions: FormControl<string>;
    groupRef: FormControl<string>;
    status: FormControl<VoucherStatus>;
  }>;

  private submitted = signal(false);

  readonly VoucherCategory = VoucherCategory;
  readonly DiscountType = DiscountType;
  readonly statuses: VoucherStatus[] = ['SCHEDULED', 'ACTIVE', 'PAUSED'];

  parserPercent = (value: number) => `${value} %`;
  parserMoney = (value: number) => `${value}`.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  parserNumber = (value: string) => {
    const result = value.replace(/\D/g, '');
    return result ? Number(result) : 0;
  };

  upper(event: Event): string {
    return (event.target as HTMLInputElement).value.toUpperCase();
  }

  constructor() {
    effect(() => {
      if (this.submitted() && !this.voucherStore.saving()) {
        this.submitted.set(false);
        if (!this.voucherStore.error()) {
          this.form?.markAsPristine();
          this.dirtyChange.emit(false);
          this.saved.emit();
        }
      }
    });

    effect(() => {
      if (!this.active() || !this.form) return;
      const mode = this.mode();
      const id = this.voucherId();
      this.form.enable({ emitEvent: false });
      if (mode === 'add') {
        this.form.reset({
          name: '',
          code: '',
          rangeDate: [],
          category: VoucherCategory.CAMPAIGN,
          quantityTotal: 100,
          discountType: DiscountType.FIXED,
          discountValue: 0,
          maxDiscountAmount: 0,
          minOrderValue: 0,
          conditions: '',
          groupRef: '',
          status: 'ACTIVE',
        }, { emitEvent: false });
      } else if (id) {
        this.loadData(id);
        if (mode === 'view') {
          this.form.disable({ emitEvent: false });
        }
      }
      this.form.markAsPristine();
      this.dirtyChange.emit(false);
    });
  }

  ngOnInit() {
    this.initForm();
    this.form.controls.discountType.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((type) => {
        const ctrl = this.form.controls.discountValue;
        ctrl.setValidators(
          type === DiscountType.PERCENT
            ? [Validators.required, Validators.min(1), Validators.max(100)]
            : [Validators.required, Validators.min(1)],
        );
        ctrl.updateValueAndValidity();
      });
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (this.form.dirty) this.dirtyChange.emit(true);
      });
  }

  initForm() {
    this.form = this.fb.group({
      name: ['', [Validators.required]],
      code: ['', [Validators.required, Validators.pattern(/^[A-Z0-9_-]+$/)]],
      rangeDate: [[] as Date[], [Validators.required]],
      category: [VoucherCategory.CAMPAIGN, [Validators.required]],
      quantityTotal: [100, [Validators.required, Validators.min(1)]],
      discountType: [DiscountType.FIXED, [Validators.required]],
      discountValue: [0, [Validators.required, Validators.min(1)]],
      maxDiscountAmount: [0],
      minOrderValue: [0],
      conditions: [''],
      groupRef: [''],
      status: ['ACTIVE' as VoucherStatus, [Validators.required]],
    });
  }

  private loadData(id: number) {
    const voucher = this.voucherStore.vouchers().find((v) => v.id === id);
    if (voucher) this.patchFormValue(voucher);
  }

  private patchFormValue(voucher: Voucher) {
    this.form.patchValue({
      name: voucher.name,
      code: voucher.code,
      rangeDate: [new Date(voucher.startAt), new Date(voucher.endAt)],
      category: voucher.category,
      quantityTotal: voucher.quantityTotal,
      discountType: voucher.discountType,
      discountValue: voucher.discountValue,
      maxDiscountAmount: voucher.maxDiscountAmount,
      minOrderValue: voucher.minOrderValue,
      conditions: voucher.conditions,
      groupRef: voucher.groupRef,
      status: voucher.status ?? 'ACTIVE',
    }, { emitEvent: false });
  }

  submit() {
    if (this.mode() === 'view') return;
    if (this.form.invalid) {
      Object.values(this.form.controls).forEach((control) => {
        if (control.invalid) {
          control.markAsDirty();
          control.updateValueAndValidity({ onlySelf: true });
        }
      });
      return;
    }
    const formValue = this.form.getRawValue();
    const request: VoucherRequest = {
      name: formValue.name,
      code: formValue.code,
      startAt: formValue.rangeDate[0],
      endAt: formValue.rangeDate[1],
      quantityTotal: formValue.quantityTotal,
      category: formValue.category,
      groupRef: formValue.groupRef,
      conditions: formValue.conditions,
      discountType: formValue.discountType,
      discountValue: formValue.discountValue,
      maxDiscountAmount: formValue.maxDiscountAmount || 0,
      minOrderValue: formValue.minOrderValue || 0,
      status: formValue.status,
      maxPerUser: 1,
    };
    const id = this.voucherId();
    if (this.mode() === 'edit' && id) {
      this.voucherStore.updateVoucher({ id, voucher: request });
    } else if (this.mode() === 'add') {
      this.voucherStore.createVoucher(request);
    } else {
      return;
    }
    this.submitted.set(true);
  }
}
