import {
  Component,
  computed,
  inject,
  input,
  OnInit,
  signal,
  viewChild,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HEADER_COLUMNS } from '@core/constants/column';
import { NzTableModule, NzTableQueryParams } from 'ng-zorro-antd/table';
import { VoucherStore } from '@domain/voucher/data-access/voucher.store';
import { DatePipe } from '@angular/common';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { NzAlertComponent } from 'ng-zorro-antd/alert';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzOptionComponent, NzSelectModule } from 'ng-zorro-antd/select';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzModalService } from 'ng-zorro-antd/modal';
import { LucideAngularModule } from 'lucide-angular';
import { FormVoucherComponent } from '@features/admin/voucher/components/voucher-form/voucher-form.component';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { NzProgressComponent } from 'ng-zorro-antd/progress';
import { CHART_COLORS } from '@shared/utils/colors';
import { confirmDelete } from '@shared/utils/confirm-delete';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import { VoucherStatusPipe } from '@shared/pipes/voucher-status.pipe';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { Mode, PRIVILEGED_ROLES } from '@core/constants/enum';
import { AuthService } from '@core/auth/auth.service';

@Component({
  selector: 'app-voucher-list',
  imports: [
    DatePipe,
    FormsModule,
    LoadingComponent,
    NzAlertComponent,
    NzButtonModule,
    NzInputModule,
    NzOptionComponent,
    NzSelectModule,
    NzTableModule,
    LucideAngularModule,
    TranslatePipe,
    NzProgressComponent,
    CurrencyFormatPipe,
    VoucherStatusPipe,
    NzTagModule,
    NzToolTipModule,
    AdminDrawerShellComponent,
    FormVoucherComponent,
  ],
  templateUrl: './voucher-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService],
})
export class VoucherListComponent implements OnInit {
  readonly embedded = input(false);
  readonly voucherStore = inject(VoucherStore);
  private authService = inject(AuthService);
  private modalService = inject(NzModalService);
  private translate = inject(TranslateService);

  readonly canApprove = computed(() => this.authService.hasAnyRole([...PRIVILEGED_ROLES]));

  readonly voucherFormRef = viewChild(FormVoucherComponent);
  readonly drawerVisible = signal(false);
  readonly drawerMode = signal<Mode>('add');
  readonly drawerVoucherId = signal<number | null>(null);
  readonly drawerDirty = signal(false);

  readonly drawerTitle = computed(() => {
    const m = this.drawerMode();
    if (m === 'add') return this.translate.instant('common.add') + ' voucher';
    if (m === 'edit') return this.translate.instant('common.edit') + ' voucher';
    return this.translate.instant('common.viewDetail');
  });

  headerColumn = HEADER_COLUMNS.VOUCHER;
  readonly chartColors = CHART_COLORS;
  pageSize = 10;

  readonly searchText = signal('');
  readonly statusFilter = signal<string | null>(null);
  readonly sortOrder = signal<'newest' | 'oldest'>('newest');

  readonly filteredVouchers = computed(() => {
    const q = this.searchText().toLowerCase().trim();
    const status = this.statusFilter();
    let list = this.voucherStore.vouchers();
    if (q) {
      list = list.filter(
        (v) => v.name.toLowerCase().includes(q) || v.code.toLowerCase().includes(q),
      );
    }
    if (status === 'PENDING') {
      list = list.filter((v) => v.status === 'PENDING_APPROVAL');
    } else if (status === 'true' || status === 'false') {
      const active = status === 'true';
      list = list.filter((v) => v.isActive === active);
    }
    return [...list].sort((a, b) =>
      this.sortOrder() === 'newest' ? b.id - a.id : a.id - b.id,
    );
  });

  ngOnInit() {
    this.loadVouchers();
  }

  loadVouchers() {
    this.voucherStore.loadVouchers({ page: 0, size: 200 });
  }

  openModal(mode: Mode, id?: number) {
    this.drawerMode.set(mode);
    this.drawerVoucherId.set(id ?? null);
    this.drawerDirty.set(false);
    this.drawerVisible.set(true);
  }

  onDrawerSaved(): void {
    this.drawerVisible.set(false);
    this.drawerDirty.set(false);
    this.loadVouchers();
  }

  submitDrawer(): void {
    this.voucherFormRef()?.submit();
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    this.pageSize = params.pageSize;
  }

  onApprove(id: number) {
    this.modalService.confirm({
      nzTitle: this.translate.instant('voucher.approve'),
      nzContent: this.translate.instant('voucher.approveConfirm'),
      nzOkText: this.translate.instant('common.confirm'),
      nzCancelText: this.translate.instant('common.cancel'),
      nzOnOk: () => this.voucherStore.approveVoucher(id),
    });
  }

  onDelete(id: number) {
    confirmDelete(this.modalService, this.translate, 'voucher.deleteTitle', () =>
      this.voucherStore.deleteVoucher(id),
    );
  }
}
