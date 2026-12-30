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
  templateUrl: './user-hub.component.html',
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
