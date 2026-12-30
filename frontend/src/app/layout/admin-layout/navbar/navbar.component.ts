import { NgClass } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  inject,
  input,
  output,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { SocketService } from '@core/services/realtime/socket.service';
import { InsightService } from '@domain/ai/data-access/insight.service';
import { Insight } from '@domain/ai/models/insight.model';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthMenuComponent } from '@shared/components/auth-menu/auth-menu.component';
import { LucideAngularModule } from 'lucide-angular';
import {
  NzBreadCrumbComponent,
  NzBreadCrumbItemComponent,
} from 'ng-zorro-antd/breadcrumb';
import {
  NzDropDownDirective,
  NzDropdownMenuComponent,
} from 'ng-zorro-antd/dropdown';
import { switchMap } from 'rxjs';
import { Breadcrumb } from '../admin-layout.component';

@Component({
  selector: 'app-navbar',
  imports: [
    AuthMenuComponent,
    LucideAngularModule,
    NgClass,
    NzBreadCrumbComponent,
    NzBreadCrumbItemComponent,
    NzDropDownDirective,
    NzDropdownMenuComponent,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NavbarComponent {
  breadcrumbs = input<Breadcrumb[]>([]);
  openCommandPalette = output<void>();
  openMobileMenu = output<void>();

  private readonly insightsSvc = inject(InsightService);
  private readonly socket = inject(SocketService);
  readonly unreadInsights = this.insightsSvc.unread;

  constructor() {
    this.insightsSvc.load().subscribe();
    this.socket
      .watchEvent<{ action: string }>('/topic/dashboard/update')
      .pipe(
        switchMap((data) =>
          data?.action === 'REFRESH' ? this.insightsSvc.load() : [],
        ),
        takeUntilDestroyed(),
      )
      .subscribe();
  }

  markRead(insight: Insight): void {
    this.insightsSvc.markRead(insight);
  }

  markAllRead(): void {
    this.insightsSvc.markAllRead();
  }
}
