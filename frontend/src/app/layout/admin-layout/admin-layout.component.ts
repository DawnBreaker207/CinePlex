import {
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import {
  ActivatedRoute,
  NavigationEnd,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { filter } from 'rxjs';
import {
  NzContentComponent,
  NzFooterComponent,
  NzLayoutModule,
} from 'ng-zorro-antd/layout';
import { SidebarComponent } from './sidebar/sidebar.component';
import { NavbarComponent } from './navbar/navbar.component';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe } from '@ngx-translate/core';
import { SocketService } from '@core/services/realtime/socket.service';
import { AuthService } from '@core/auth/auth.service';
import { ADMIN_ENTRY_ROLES, MANAGER_ROLES, PRIVILEGED_ROLES } from '@core/constants/enum';

export interface Breadcrumb {
  label: string;
  url: string;
}

@Component({
  selector: 'app-admin-layout',
  imports: [
    NzContentComponent,
    NzLayoutModule,
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
    NzFooterComponent,
    NzIconDirective,
    SidebarComponent,
    NavbarComponent,
    TranslatePipe,
  ],
  templateUrl: './admin-layout.component.html',
  styleUrl: './admin-layout.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayoutComponent implements OnInit {
  private router = inject(Router);
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly socketService = inject(SocketService);
  private readonly authService = inject(AuthService);

  ngOnInit() {
    this.socketService.ensureConnected();
    this.destroyRef.onDestroy(() => this.socketService.disconnect());
    this.breadcrumbs.set(this.createBreadcrumbs(this.activatedRoute.root));
    this.updateChatVisibility(this.router.url);

    // Rebuild breadcrumbs on route change
    this.router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((event) => {
        this.breadcrumbs.set(this.createBreadcrumbs(this.activatedRoute.root));
        this.updateChatVisibility(event.urlAfterRedirects);
      });
  }

  breadcrumbs = signal<Breadcrumb[]>([]);
  showFloatingChat = signal(true);
  isCollapsed = false;

  private updateChatVisibility(url: string) {
    const clean = url.split('?')[0];
    const canUseAi = this.authService.hasAnyRole([...MANAGER_ROLES]);
    this.showFloatingChat.set(
      canUseAi && !clean.startsWith('/admin/pos') && !clean.startsWith('/admin/checkin'),
    );
  }
  protected readonly date = new Date();

  // Mobile fallback: the sider is hidden below md, so the same destinations
  // ride a horizontal strip. Labels/icons mirror sidebar.component.html.
  private readonly allMobileNav = [
    { path: '/admin/dashboard', icon: 'dashboard', label: 'sidebar.statistics', roles: MANAGER_ROLES },
    { path: '/admin/ai-insights', icon: 'radar-chart', label: 'sidebar.aiInsights', roles: MANAGER_ROLES },
    { path: '/admin/pos', icon: 'shopping-cart', label: 'sidebar.pos', roles: ADMIN_ENTRY_ROLES },
    { path: '/admin/checkin', icon: 'scan', label: 'sidebar.checkin', roles: ADMIN_ENTRY_ROLES },
    { path: '/admin/movie', icon: 'play-square', label: 'common.movies', roles: MANAGER_ROLES },
    { path: '/admin/theater', icon: 'shop', label: 'sidebar.theaters', roles: MANAGER_ROLES },
    { path: '/admin/showtime', icon: 'calendar', label: 'sidebar.showtimes', roles: MANAGER_ROLES },
    { path: '/admin/combos', icon: 'gift', label: 'sidebar.combos', roles: MANAGER_ROLES },
    { path: '/admin/campaigns', icon: 'fire', label: 'sidebar.campaigns', roles: MANAGER_ROLES },
    { path: '/admin/pricing', icon: 'dollar', label: 'sidebar.pricing', roles: MANAGER_ROLES },
    { path: '/admin/reservation', icon: 'ordered-list', label: 'sidebar.bookings', roles: MANAGER_ROLES },
    { path: '/admin/voucher', icon: 'tags', label: 'profile.voucher', roles: MANAGER_ROLES },
    { path: '/admin/article', icon: 'file-text', label: 'sidebar.articles', roles: ADMIN_ENTRY_ROLES },
    { path: '/admin/refund', icon: 'transaction', label: 'sidebar.refunds', roles: PRIVILEGED_ROLES },
    { path: '/admin/user', icon: 'team', label: 'sidebar.users', roles: PRIVILEGED_ROLES },
    { path: '/admin/audit-logs', icon: 'audit', label: 'sidebar.audit', roles: PRIVILEGED_ROLES },
    { path: '/admin/permission', icon: 'safety-certificate', label: 'sidebar.permissions', roles: PRIVILEGED_ROLES },
  ];

  get mobileNav() {
    return this.allMobileNav.filter((item) => this.authService.hasAnyRole([...item.roles]));
  }

  toggleCollapse(collapsed: boolean) {
    this.isCollapsed = collapsed;
  }

  // Walk the Router tree collecting data.breadcrumb
  private createBreadcrumbs(
    route: ActivatedRoute,
    url: string = '',
    breadcrumbs: Breadcrumb[] = [],
  ): Breadcrumb[] {
    const children: ActivatedRoute[] = route.children;

    if (children.length === 0) {
      return breadcrumbs;
    }

    for (const child of children) {
      const routeURL: string = child.snapshot.url
        .map((segment) => segment.path)
        .join('/');

      if (routeURL !== '') {
        url += `/${routeURL}`;
      }

      // Only routes carrying data.breadcrumb
      const label = child.snapshot.data['breadcrumb'];
      if (label) {
        breadcrumbs.push({ label, url });
      }

      return this.createBreadcrumbs(child, url, breadcrumbs);
    }
    return breadcrumbs;
  }
}
