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
import { ChatComponent } from '@shared/components/chat/chat.component';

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
    ChatComponent,
  ],
  templateUrl: './admin-layout.component.html',
  styleUrl: './admin-layout.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayoutComponent implements OnInit {
  private router = inject(Router);
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit() {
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
    this.showFloatingChat.set(
      !clean.startsWith('/admin/pos') && !clean.startsWith('/admin/checkin'),
    );
  }
  protected readonly date = new Date();

  // Mobile fallback: the sider is hidden below md, so the same destinations
  // ride a horizontal strip. Labels/icons mirror sidebar.component.html.
  readonly mobileNav = [
    { path: '/admin/dashboard', icon: 'appstore', label: 'sidebar.statistics' },
    { path: '/admin/movie', icon: 'play-square', label: 'common.movies' },
    { path: '/admin/theater', icon: 'shop', label: 'sidebar.theaters' },
    { path: '/admin/showtime', icon: 'calendar', label: 'sidebar.showtimes' },
    { path: '/admin/reservation', icon: 'ordered-list', label: 'sidebar.bookings' },
    { path: '/admin/checkin', icon: 'scan', label: 'sidebar.checkin' },
    { path: '/admin/voucher', icon: 'tags', label: 'profile.voucher' },
    { path: '/admin/refund', icon: 'transaction', label: 'sidebar.refunds' },
    { path: '/admin/user', icon: 'team', label: 'sidebar.users' },
    { path: '/admin/article', icon: 'file-text', label: 'sidebar.articles' },
    { path: '/admin/audit-logs', icon: 'audit', label: 'sidebar.audit' },
    { path: '/admin/permission', icon: 'safety-certificate', label: 'sidebar.permissions' },
  ];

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
