import {
  ChangeDetectionStrategy,
  Component,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzTableModule } from 'ng-zorro-antd/table';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { AsyncViewComponent } from '@shared/components/async-view/async-view.component';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { ToastService } from '@core/services/ui/toast.service';
import {
  AdminComboDto,
  AdminComboPayload,
} from '@domain/reservation/data-access/counter-ops.service';
import { CombosStore } from './combos.store';
import { ComboFormModalComponent } from './components/combo-form-modal/combo-form-modal.component';

@Component({
  selector: 'app-admin-combos',
  imports: [
    FormsModule,
    TranslatePipe,
    NzButtonModule,
    LucideAngularModule,
    NzInputModule,
    NzSwitchModule,
    NzTableModule,
    NzTagModule,
    AsyncViewComponent,
    CurrencyFormatPipe,
    ComboFormModalComponent,
  ],
  templateUrl: './combos.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminCombosComponent implements OnInit {
  readonly store = inject(CombosStore);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly modalVisible = signal(false);
  readonly editingItem = signal<AdminComboDto | null>(null);

  ngOnInit(): void {
    this.store.load();
  }

  openCreate(): void {
    this.editingItem.set(null);
    this.modalVisible.set(true);
  }

  openEdit(item: AdminComboDto): void {
    this.editingItem.set(item);
    this.modalVisible.set(true);
  }

  closeModal(): void {
    this.modalVisible.set(false);
  }

  save(payload: AdminComboPayload): void {
    this.store.save(
      this.editingItem()?.id ?? null,
      payload,
      () => {
        this.modalVisible.set(false);
        this.toast.createNotification({
          type: 'success',
          title: this.translate.instant('admin.combo.manage'),
          message: this.translate.instant('common.saveSuccess'),
        });
      },
      (msg) => {
        this.toast.createNotification({
          type: 'error',
          title: this.translate.instant('admin.combo.manage'),
          message: msg,
        });
      },
    );
  }

  toggleActive(item: AdminComboDto, active: boolean): void {
    this.store.toggleActive(item, active, (msg) => {
      this.toast.createNotification({
        type: 'error',
        title: this.translate.instant('admin.combo.manage'),
        message: msg,
      });
    });
  }
}
