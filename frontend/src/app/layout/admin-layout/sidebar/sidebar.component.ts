import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { AuthService } from '@core/auth/auth.service';
import { TranslatePipe } from '@ngx-translate/core';
import { LucideAngularModule } from 'lucide-angular';
import { NzSiderComponent } from 'ng-zorro-antd/layout';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { filter } from 'rxjs';
import { ADMIN_NAV_GROUPS, AdminNavGroup } from '../admin-nav.config';

@Component({
  selector: 'app-sidebar',
  imports: [
    LucideAngularModule,
    NzSiderComponent,
    NzToolTipModule,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SidebarComponent {
  isCollapsed = input<boolean>(false);
  triggerCollapsed = output<boolean>();

  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly currentUrl = signal(this.router.url);

  readonly visibleGroups = computed<AdminNavGroup[]>(() =>
    ADMIN_NAV_GROUPS.map((group) => ({
      ...group,
      items: group.items.filter((item) =>
        this.authService.hasAnyRole([...item.roles]),
      ),
    })).filter((group) => group.items.length > 0),
  );

  constructor() {
    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((e) => {
        this.currentUrl.set(e.urlAfterRedirects);
      });
  }

  isActive(path: string, exact = false): boolean {
    const url = this.currentUrl().split('?')[0];
    return exact ? url === path : url.startsWith(path);
  }
}
