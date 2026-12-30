import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '@core/auth/auth.service';
import { AuthStore } from '@core/auth/auth.store';
import { PROFILE_MENU } from '@core/constants/column';
import { ADMIN_ENTRY_ROLES } from '@core/constants/enum';
import { AdminDisplaySettingsService } from '@core/services/ui/admin-display-settings.service';
import { SettingsService } from '@core/services/ui/settings.service';
import { UserStore } from '@domain/user/data-access/user.store';
import { TranslatePipe } from '@ngx-translate/core';
import { AppSwitchComponent } from '@shared/components/app-switch/app-switch.component';
import { LucideAngularModule } from 'lucide-angular';
import { NzAvatarModule } from 'ng-zorro-antd/avatar';
import { NzDropDownModule } from 'ng-zorro-antd/dropdown';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';

interface MenuItem {
  title: string;
  icon: string;
  link?: string;
  action?: () => void;
  role: 'admin' | 'user' | 'both';
  isDanger?: boolean;
}

@Component({
  selector: 'app-auth-menu',
  imports: [
    RouterLink,
    LucideAngularModule,
    NzDropDownModule,
    NzIconModule,
    NzAvatarModule,
    NzToolTipModule,
    AppSwitchComponent,
    TranslatePipe,
  ],
  templateUrl: './auth-menu.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuthMenuComponent {
  readonly adminMode = input<boolean>(false);
  readonly menuOpen = signal(false);

  private authStore = inject(AuthStore);
  private router = inject(Router);
  readonly authService = inject(AuthService);
  readonly settings = inject(SettingsService);
  readonly displaySettings = inject(AdminDisplaySettingsService);
  readonly userStore = inject(UserStore);
  private readonly userIdSignal = this.authStore.userId;
  private lastLoadedUserId: number | null = null;

  constructor() {
    effect(() => {
      const userId = this.userIdSignal();
      // Skip redundant reloads if this effect re-runs for the same id.
      if (userId && userId !== this.lastLoadedUserId) {
        this.lastLoadedUserId = userId;
        this.userStore.loadUser(userId);
      }
    });
  }

  public readonly profileMenu: MenuItem[] = PROFILE_MENU.map((item) => ({
    ...item,
    action: item.action === 'logout' ? () => this.logout() : undefined,
  })) as MenuItem[];

  filterMenu = computed(() => {
    if (!this.authService.isAuthenticated()) {
      return this.profileMenu.filter(
        (item) => item.role === 'both' && !item.action,
      );
    }
    if (this.adminMode()) {
      // Inside Admin Console, drop consumer-only shortcuts (e.g. favorites).
      return this.profileMenu.filter((item) => item.link !== '/favorites');
    }
    return this.profileMenu;
  });

  handleItemClick(item: MenuItem) {
    this.menuOpen.set(false);
    if (item.action) {
      item.action();
    } else if (item.link) {
      this.router.navigate([item.link]);
    }
  }

  login() {
    this.router.navigate(['/login']);
  }

  readonly isAdmin = computed(() =>
    this.authService.hasAnyRole([...ADMIN_ENTRY_ROLES]),
  );

  goAdmin() {
    this.router.navigate(['/admin']);
  }

  toggleLang(en: boolean) {
    this.settings.setLang(en ? 'en' : 'vi');
  }

  logout() {
    this.authStore.logout();
  }
}
