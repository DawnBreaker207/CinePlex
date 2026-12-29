import { Routes } from '@angular/router';
import { AdminLayoutComponent } from '../../layout/admin-layout/admin-layout.component';
import { roleGuard } from '@core/guards/role.guard';
import { ADMIN_ENTRY_ROLES, MANAGER_ROLES, PRIVILEGED_ROLES } from '@core/constants/enum';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    children: [
      {
        path: '',
        redirectTo: 'dashboard',
        pathMatch: 'full',
      },
      {
        path: 'dashboard',
        title: 'admin.dashboard',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/dashboard/dashboard.component').then(
            (m) => m.DashboardComponent,
          ),
      },
      {
        path: 'movie',
        title: 'admin.movie',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/movie/movie.component').then(
            (m) => m.MovieComponent,
          ),
      },
      {
        path: 'theater',
        title: 'admin.theater',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/theater/theater.component').then(
            (m) => m.TheaterComponent,
          ),
      },
      {
        path: 'theater/:theaterId/rooms',
        title: 'admin.room.title',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/theater/rooms/rooms.component').then(
            (m) => m.RoomsComponent,
          ),
      },
      {
        path: 'showtime',
        title: 'admin.showtime',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/showtime/showtime.component').then(
            (m) => m.ShowtimeComponent,
          ),
      },
      {
        path: 'reservation',
        title: 'admin.reservation',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/reservation/reservation.component').then(
            (m) => m.ReservationComponent,
          ),
      },
      {
        path: 'pos',
        title: 'sidebar.pos',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES },
        loadComponent: () =>
          import('@features/admin/counter-sale/counter-sale.component').then(
            (m) => m.CounterSaleComponent,
          ),
      },
      {
        path: 'checkin',
        title: 'admin.checkin',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES },
        loadComponent: () =>
          import('@features/admin/check-in/check-in.component').then(
            (m) => m.CheckInComponent,
          ),
      },
      {
        path: 'user',
        title: 'admin.user',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES },
        loadComponent: () =>
          import('@features/admin/user/user.component').then(
            (m) => m.UserComponent,
          ),
      },
      {
        path: 'article',
        title: 'admin.article',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES },
        loadComponent: () =>
          import('@features/admin/article/article.component').then(
            (m) => m.ArticleComponent,
          ),
      },
      {
        path: 'combos',
        title: 'admin.combo.manage',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/combos/combos.component').then(
            (m) => m.AdminCombosComponent,
          ),
      },
      {
        path: 'campaigns',
        title: 'admin.campaign.manage',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/campaigns/campaigns.component').then(
            (m) => m.AdminCampaignsComponent,
          ),
      },
      {
        path: 'pricing',
        title: 'admin.pricing.manage',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/pricing/pricing.component').then(
            (m) => m.AdminPricingComponent,
          ),
      },
      {
        path: 'voucher',
        title: 'admin.voucher',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import(
            '@features/admin/voucher/pages/voucher-list/voucher-list.component'
          ).then((m) => m.VoucherListComponent),
      },
      {
        path: 'audit-logs',
        title: 'admin.audit.title',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES },
        loadComponent: () =>
          import('@features/admin/audit/audit.component').then(
            (m) => m.AuditComponent,
          ),
      },
      {
        path: 'refund',
        title: 'admin.refund',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES },
        loadComponent: () =>
          import('@features/admin/refund/refund.component').then(
            (m) => m.RefundComponent,
          ),
      },
      {
        path: 'permission',
        title: 'admin.permission',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES },
        loadComponent: () =>
          import('@features/admin/permission/permission.component').then(
            (m) => m.PermissionComponent,
          ),
      },
      {
        path: 'ai-insights',
        title: 'sidebar.aiInsights',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES },
        loadComponent: () =>
          import('@features/admin/ai-insights/ai-insights.component').then(
            (m) => m.AiInsightsComponent,
          ),
      },
      {
        path: 'customers',
        title: 'sidebar.customers',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES },
        loadComponent: () =>
          import('@features/admin/customers/customer-lookup.component').then(
            (m) => m.CustomerLookupComponent,
          ),
      },
      {
        path: 'jobs',
        title: 'sidebar.jobs',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES },
        loadComponent: () =>
          import('@features/admin/jobs/batch-jobs.component').then(
            (m) => m.BatchJobsComponent,
          ),
      },
    ],
  },
];
