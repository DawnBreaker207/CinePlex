import {
  Component,
  input,
  output,
  ChangeDetectionStrategy,
  inject,
  signal,
} from '@angular/core';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import {
  NzMenuDirective,
  NzMenuItemComponent,
  NzSubMenuComponent,
} from 'ng-zorro-antd/menu';
import { NzSiderComponent } from 'ng-zorro-antd/layout';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { animate, style, transition, trigger } from '@angular/animations';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES, PRIVILEGED_ROLES } from '@core/constants/enum';

type SidebarGroup = 'operations' | 'cinema' | 'commercial' | 'system';

const GROUP_PREFIXES: Record<SidebarGroup, string[]> = {
  operations: [
    '/admin/pos',
    '/admin/checkin',
    '/admin/reservation',
    '/admin/refund',
    '/admin/customers',
  ],
  cinema: ['/admin/movie', '/admin/theater', '/admin/showtime'],
  commercial: [
    '/admin/pricing',
    '/admin/combos',
    '/admin/voucher',
    '/admin/campaigns',
    '/admin/article',
  ],
  system: [
    '/admin/user',
    '/admin/permission',
    '/admin/audit-logs',
    '/admin/jobs',
  ],
};

function resolveGroupForUrl(url: string): SidebarGroup | null {
  const clean = url.split('?')[0];
  for (const [group, prefixes] of Object.entries(GROUP_PREFIXES) as [
    SidebarGroup,
    string[],
  ][]) {
    if (prefixes.some((p) => clean.startsWith(p))) {
      return group;
    }
  }
  return null;
}

@Component({
  selector: 'app-sidebar',
  imports: [
    NzIconDirective,
    NzMenuDirective,
    NzMenuItemComponent,
    NzSubMenuComponent,
    NzSiderComponent,
    NzToolTipModule,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.css',
  animations: [
    trigger('iconFade', [
      transition('open <=> closed', [
        style({ opacity: 0, transform: 'scale(0.6)' }),
        animate(
          '220ms cubic-bezier(0.4, 0, 0.2, 1)',
          style({ opacity: 1, transform: 'scale(1)' }),
        ),
      ]),
    ]),
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SidebarComponent {
  isCollapsed = input<boolean>(false);
  triggerCollapsed = output<boolean>();

  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly currentUrl = signal(this.router.url);

  readonly openGroup = signal<SidebarGroup | null>(
    resolveGroupForUrl(this.router.url) ?? 'operations',
  );

  constructor() {
    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((e) => {
        this.currentUrl.set(e.urlAfterRedirects);
        const activeGroup = resolveGroupForUrl(e.urlAfterRedirects);
        if (activeGroup) {
          this.openGroup.set(activeGroup);
        }
      });
  }

  canManage(): boolean {
    return this.authService.hasAnyRole([...MANAGER_ROLES]);
  }

  isPrivileged(): boolean {
    return this.authService.hasAnyRole([...PRIVILEGED_ROLES]);
  }

  onOpenChange(group: SidebarGroup, opened: boolean): void {
    if (opened) {
      this.openGroup.set(group);
    } else if (this.openGroup() === group) {
      this.openGroup.set(null);
    }
  }

  isActive(path: string): boolean {
    const url = this.currentUrl().split('?')[0];
    // Prefix match so children (e.g. /admin/theater/:id/rooms) keep the
    // parent highlighted; dashboard stays exact to avoid always-on state.
    return path === '/admin/dashboard' ? url === path : url.startsWith(path);
  }
}
