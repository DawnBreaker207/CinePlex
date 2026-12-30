import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  HostListener,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  ActivatedRoute,
  NavigationEnd,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES } from '@core/constants/enum';
import { SocketService } from '@core/services/realtime/socket.service';
import { AdminDisplaySettingsService } from '@core/services/ui/admin-display-settings.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ChatComponent } from '@shared/components/chat/chat.component';
import {
  CommandItem,
  CommandPaletteComponent,
} from '@shared/components/command-palette/command-palette.component';
import { LucideAngularModule } from 'lucide-angular';
import { NzDrawerModule } from 'ng-zorro-antd/drawer';
import {
  NzContentComponent,
  NzLayoutModule,
} from 'ng-zorro-antd/layout';
import { filter } from 'rxjs';
import {
  ADMIN_NAV_GROUPS,
  COMMAND_PALETTE_EXTRA_ITEMS,
  AdminNavGroup,
  FOCUS_MODE_PREFIXES,
} from './admin-nav.config';
import { NavbarComponent } from './navbar/navbar.component';
import { SidebarComponent } from './sidebar/sidebar.component';

export interface Breadcrumb {
  label: string;
  url: string;
}

@Component({
  selector: 'app-admin-layout',
  imports: [
    ChatComponent,
    CommandPaletteComponent,
    LucideAngularModule,
    NavbarComponent,
    NzContentComponent,
    NzDrawerModule,
    NzLayoutModule,
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
    SidebarComponent,
    TranslatePipe,
  ],
  templateUrl: './admin-layout.component.html',
  styleUrl: './admin-layout.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayoutComponent implements OnInit {
  private readonly router = inject(Router);
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly socketService = inject(SocketService);
  private readonly authService = inject(AuthService);
  private readonly translate = inject(TranslateService);
  readonly displaySettings = inject(AdminDisplaySettingsService);

  readonly breadcrumbs = signal<Breadcrumb[]>([]);
  readonly showFloatingChat = signal(true);
  readonly isCollapsed = signal(this.displaySettings.sidebarDefaultCollapsed());
  readonly mobileMenuOpen = signal(false);
  readonly commandPaletteOpen = signal(false);

  readonly visibleGroups = computed<AdminNavGroup[]>(() =>
    ADMIN_NAV_GROUPS.map((group) => ({
      ...group,
      items: group.items.filter((item) =>
        this.authService.hasAnyRole([...item.roles]),
      ),
    })).filter((group) => group.items.length > 0),
  );

  readonly commandItems = computed<CommandItem[]>(() => {
    // Re-evaluate when language changes
    this.displaySettings.lang();
    const primary = this.visibleGroups().flatMap((group) => {
      const groupLabel = this.translate.instant(group.labelKey);
      return group.items.map((item) => ({
        label: this.translate.instant(item.labelKey),
        route: item.path,
        icon: item.icon,
        group: groupLabel,
      }));
    });
    const extras = COMMAND_PALETTE_EXTRA_ITEMS.filter((item) =>
      this.authService.hasAnyRole([...item.roles]),
    ).map((item) => ({
      label: this.translate.instant(item.labelKey),
      route: item.path,
      icon: item.icon,
      group: this.translate.instant(item.groupKey),
    }));
    return [...primary, ...extras];
  });

  constructor() {
    effect(() => {
      this.isCollapsed.set(this.displaySettings.sidebarDefaultCollapsed());
    });
  }

  ngOnInit(): void {
    this.socketService.ensureConnected();
    this.destroyRef.onDestroy(() => this.socketService.disconnect());
    this.breadcrumbs.set(this.createBreadcrumbs(this.activatedRoute.root));
    this.applyRouteMode(this.router.url);

    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((event) => {
        this.breadcrumbs.set(this.createBreadcrumbs(this.activatedRoute.root));
        this.applyRouteMode(event.urlAfterRedirects);
        this.mobileMenuOpen.set(false);
      });
  }

  @HostListener('window:keydown', ['$event'])
  onGlobalKeydown(event: KeyboardEvent): void {
    if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
      event.preventDefault();
      this.commandPaletteOpen.update((v) => !v);
    }
  }

  toggleCollapse(collapsed: boolean): void {
    this.isCollapsed.set(collapsed);
    this.displaySettings.setSidebarDefaultCollapsed(collapsed);
  }

  private applyRouteMode(url: string): void {
    const clean = url.split('?')[0];
    const isFocus = FOCUS_MODE_PREFIXES.some((prefix) =>
      clean.startsWith(prefix),
    );
    const canUseAi = this.authService.hasAnyRole([...MANAGER_ROLES]);
    this.showFloatingChat.set(canUseAi && !isFocus);
  }

  private createBreadcrumbs(
    route: ActivatedRoute,
    url = '',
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

      const label = child.snapshot.data['breadcrumb'];
      if (label) {
        breadcrumbs.push({ label, url });
      }

      return this.createBreadcrumbs(child, url, breadcrumbs);
    }
    return breadcrumbs;
  }
}
