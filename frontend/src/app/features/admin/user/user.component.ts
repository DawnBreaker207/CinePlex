import {
  Component,
  computed,
  inject,
  input,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzTableModule, NzTableQueryParams } from 'ng-zorro-antd/table';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSwitchModule } from 'ng-zorro-antd/switch';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { DatePipe } from '@angular/common';
import { NzTagComponent } from 'ng-zorro-antd/tag';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { FormsModule } from '@angular/forms';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { IsDeletedPipe } from '@shared/pipes/is-deleted.pipe';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { UserStore } from '@domain/user/data-access/user.store';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { NzModalService } from 'ng-zorro-antd/modal';

@Component({
  selector: 'app-user',
  imports: [
    NzTableModule,
    NzInputModule,
    NzSwitchModule,
    NzIconModule,
    NzAlertModule,
    NzToolTipModule,
    DatePipe,
    IsDeletedPipe,
    NzTagComponent,
    FormsModule,
    LoadingComponent,
    TranslatePipe,
  ],
  templateUrl: './user.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService],
})
export class UserComponent implements OnInit {
  readonly embedded = input(false);
  readonly userStore = inject(UserStore);
  private modalService = inject(NzModalService);
  private translate = inject(TranslateService);

  readonly searchText = signal('');
  readonly statusFilter = signal<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL');
  pageIndex = 1;
  pageSize = 10;

  readonly activeCount = computed(() => this.userStore.users().filter((u) => u.isActive).length);
  readonly lockedCount = computed(() => this.userStore.users().filter((u) => !u.isActive).length);
  readonly filteredUsers = computed(() => {
    const q = this.searchText().toLowerCase().trim();
    const f = this.statusFilter();
    return this.userStore.users().filter((u) => {
      if (f === 'ACTIVE' && !u.isActive) return false;
      if (f === 'INACTIVE' && u.isActive) return false;
      if (!q) return true;
      return (
        u.username.toLowerCase().includes(q) ||
        u.email.toLowerCase().includes(q) ||
        (u.role || '').toLowerCase().includes(q)
      );
    });
  });

  ngOnInit() {
    this.loadUsers();
  }

  loadUsers() {
    this.userStore.loadUsers({ page: this.pageIndex - 1, size: this.pageSize });
  }

  initials(username: string): string {
    return (username || '?').slice(0, 2).toUpperCase();
  }

  roleColor(role: string): string {
    const r = (role || '').toUpperCase();
    if (r.includes('OWNER') || r.includes('ADMIN')) return 'red';
    if (r.includes('MANAGER')) return 'purple';
    if (r.includes('STAFF')) return 'blue';
    return 'default';
  }

  updateStatus(id: number, isActive: boolean) {
    this.modalService.confirm({
      nzTitle: this.translate.instant('admin.user.statusTitle'),
      nzContent: this.translate.instant('admin.user.statusContent'),
      nzOkText: this.translate.instant('common.confirm'),
      nzOkDanger: !isActive,
      nzCancelText: this.translate.instant('common.cancel'),
      nzOnOk: () => this.userStore.updateUserStatus({ id, isActive }),
    });
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    const { pageIndex, pageSize } = params;
    this.pageIndex = pageIndex;
    this.pageSize = pageSize;
    this.loadUsers();
  }
}
