import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { UserComponent } from './user.component';
import { PermissionComponent } from '../permission/permission.component';

type UserHubTab = 'users' | 'permissions';

@Component({
  selector: 'app-user-hub',
  imports: [TranslatePipe, LucideAngularModule, UserComponent, PermissionComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="admin-page space-y-5">
      <div class="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3 pb-3 border-b border-[var(--color-border)]">
        <div>
          <h1 class="text-lg font-semibold text-[var(--color-surface)] tracking-tight m-0">
            {{ 'sidebar.accounts' | translate }}
          </h1>
        </div>
      </div>

      <div role="tablist" class="admin-segmented">
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'users'"
          [attr.data-active]="activeTab() === 'users'"
          (click)="setTab('users')"
        >
          <i-lucide name="users" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'sidebar.users' | translate }}</span>
        </button>
        <button
          type="button"
          role="tab"
          class="admin-segmented-btn h-9 px-3.5 inline-flex items-center gap-1.5"
          [attr.aria-selected]="activeTab() === 'permissions'"
          [attr.data-active]="activeTab() === 'permissions'"
          (click)="setTab('permissions')"
        >
          <i-lucide name="shield-check" [size]="14" [strokeWidth]="1.75" aria-hidden="true" />
          <span>{{ 'sidebar.permissions' | translate }}</span>
        </button>
      </div>

      @if (activeTab() === 'permissions') {
        <app-permission [embedded]="true" />
      } @else {
        <app-user [embedded]="true" />
      }
    </div>
  `,
})
export class UserHubComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly activeTab = signal<UserHubTab>('users');

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.get('tab') === 'permissions') {
      this.activeTab.set('permissions');
    }
  }

  setTab(tab: UserHubTab): void {
    this.activeTab.set(tab);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: tab === 'users' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
