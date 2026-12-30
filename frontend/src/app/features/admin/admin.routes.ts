import { inject } from '@angular/core';
import { Router, Routes } from '@angular/router';
import { AdminLayoutComponent } from '../../layout/admin-layout/admin-layout.component';
import { roleGuard } from '@core/guards/role.guard';
import { adminHomeGuard } from '@core/guards/admin-home.guard';
import { ADMIN_ENTRY_ROLES, MANAGER_ROLES, PRIVILEGED_ROLES } from '@core/constants/enum';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    children: [
      {
        path: '',
        pathMatch: 'full',
        canActivate: [adminHomeGuard],
        children: [],
      },
      {
        path: 'dashboard',
        title: 'admin.dashboard',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'admin.dashboard' },
        loadComponent: () =>
          import('@features/admin/dashboard/dashboard.component').then(
            (m) => m.DashboardComponent,
          ),
      },
      {
        path: 'movie',
        title: 'admin.movie',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'admin.movie' },
        loadComponent: () =>
          import('@features/admin/movie/movie.component').then(
            (m) => m.MovieComponent,
          ),
      },
      {
        path: 'movie/new',
        title: 'movie.form.newTitle',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'movie.form.newTitle', mode: 'add' },
        loadComponent: () =>
          import('@features/admin/movie/form/manual/movie-form.component').then(
            (m) => m.FormMovieComponent,
          ),
      },
      {
        path: 'movie/:id',
        title: 'movie.form.editTitle',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'movie.form.editTitle', mode: 'edit' },
        loadComponent: () =>
          import('@features/admin/movie/form/manual/movie-form.component').then(
            (m) => m.FormMovieComponent,
          ),
      },
      {
        path: 'theater',
        title: 'admin.theater',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'admin.theater' },
        loadComponent: () =>
          import('@features/admin/theater/theater.component').then(
            (m) => m.TheaterComponent,
          ),
      },
      {
        path: 'theater/:theaterId/rooms',
        title: 'admin.room.title',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'admin.room.title' },
        loadComponent: () =>
          import('@features/admin/theater/rooms/rooms.component').then(
            (m) => m.RoomsComponent,
          ),
      },
      {
        path: 'showtime',
        title: 'admin.showtime',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'admin.showtime' },
        loadComponent: () =>
          import('@features/admin/showtime/showtime.component').then(
            (m) => m.ShowtimeComponent,
          ),
      },
      {
        path: 'reservation',
        title: 'sidebar.bookings',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'sidebar.bookings' },
        loadComponent: () =>
          import('@features/admin/reservation/reservation-hub.component').then(
            (m) => m.ReservationHubComponent,
          ),
      },
      {
        path: 'pos',
        title: 'sidebar.pos',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES, breadcrumb: 'sidebar.pos' },
        loadComponent: () =>
          import('@features/admin/counter-sale/counter-sale.component').then(
            (m) => m.CounterSaleComponent,
          ),
      },
      {
        path: 'checkin',
        redirectTo: () => inject(Router).parseUrl('/admin/pos?tab=checkin'),
        pathMatch: 'full',
      },
      {
        path: 'user',
        title: 'sidebar.accounts',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES, breadcrumb: 'sidebar.accounts' },
        loadComponent: () =>
          import('@features/admin/user/user-hub.component').then(
            (m) => m.UserHubComponent,
          ),
      },
      {
        path: 'article',
        title: 'admin.article',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES, breadcrumb: 'admin.article' },
        loadComponent: () =>
          import('@features/admin/article/article.component').then(
            (m) => m.ArticleComponent,
          ),
      },
      {
        path: 'article/new',
        title: 'article.form.newTitle',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES, breadcrumb: 'article.form.newTitle' },
        loadComponent: () =>
          import('@features/admin/article/form/article-form.component').then(
            (m) => m.ArticleFormComponent,
          ),
      },
      {
        path: 'article/:id',
        title: 'article.form.editTitle',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES, breadcrumb: 'article.form.editTitle' },
        loadComponent: () =>
          import('@features/admin/article/form/article-form.component').then(
            (m) => m.ArticleFormComponent,
          ),
      },
      {
        path: 'combos',
        title: 'admin.combo.manage',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'sidebar.combos' },
        loadComponent: () =>
          import('@features/admin/combos/combos.component').then(
            (m) => m.AdminCombosComponent,
          ),
      },
      {
        path: 'promotions',
        title: 'sidebar.promotions',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'sidebar.promotions' },
        loadComponent: () =>
          import('@features/admin/promotions/promotions-hub.component').then(
            (m) => m.PromotionsHubComponent,
          ),
      },
      {
        path: 'campaigns',
        redirectTo: () => inject(Router).parseUrl('/admin/promotions?tab=campaigns'),
        pathMatch: 'full',
      },
      {
        path: 'pricing',
        title: 'admin.pricing.manage',
        canActivate: [roleGuard],
        data: { roles: MANAGER_ROLES, breadcrumb: 'sidebar.pricing' },
        loadComponent: () =>
          import('@features/admin/pricing/pricing.component').then(
            (m) => m.AdminPricingComponent,
          ),
      },
      {
        path: 'voucher',
        redirectTo: () => inject(Router).parseUrl('/admin/promotions'),
        pathMatch: 'full',
      },
      {
        path: 'audit-logs',
        title: 'sidebar.monitoring',
        canActivate: [roleGuard],
        data: { roles: PRIVILEGED_ROLES, breadcrumb: 'sidebar.monitoring' },
        loadComponent: () =>
          import('@features/admin/audit/monitoring-hub.component').then(
            (m) => m.MonitoringHubComponent,
          ),
      },
      {
        path: 'refund',
        redirectTo: () => inject(Router).parseUrl('/admin/reservation?tab=refunds'),
        pathMatch: 'full',
      },
      {
        path: 'permission',
        redirectTo: () => inject(Router).parseUrl('/admin/user?tab=permissions'),
        pathMatch: 'full',
      },
      {
        path: 'ai-insights',
        redirectTo: () => inject(Router).parseUrl('/admin/dashboard?tab=ai'),
        pathMatch: 'full',
      },
      {
        path: 'customers',
        title: 'sidebar.customers',
        canActivate: [roleGuard],
        data: { roles: ADMIN_ENTRY_ROLES, breadcrumb: 'sidebar.customers' },
        loadComponent: () =>
          import('@features/admin/customers/customer-lookup.component').then(
            (m) => m.CustomerLookupComponent,
          ),
      },
      {
        path: 'jobs',
        redirectTo: () => inject(Router).parseUrl('/admin/audit-logs?tab=jobs'),
        pathMatch: 'full',
      },
    ],
  },
];
