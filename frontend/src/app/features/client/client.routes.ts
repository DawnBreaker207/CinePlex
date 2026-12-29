import { Routes } from '@angular/router';
import { MainLayoutComponent } from '../../layout/main-layout/main-layout.component';
import { AuthGuard } from '@core/guards/auth.guard';
import { canDeactivateReservation } from '@core/guards/can-deactivate-reservation.guard';
import { RedirectGuard } from '@core/guards/redirect.guard';

export const CLIENT_ROUTES: Routes = [
  {
    path: '',
    component: MainLayoutComponent,
    children: [
      { path: '', redirectTo: 'home', pathMatch: 'full' },
      {
        path: 'home',
        title: 'client.home',
        loadComponent: () =>
          import('@features/client/home/home.component').then((m) => m.HomeComponent),
      },
      {
        path: 'movies',
        title: 'client.movies',
        data: { preload: true },
        loadComponent: () =>
          import('@features/client/movies/movies.component').then((m) => m.MoviesComponent),
      },
      {
        path: 'showtimes',
        title: 'nav.showtimes',
        data: { preload: true },
        loadComponent: () =>
          import('@features/client/showtimes/showtimes.component').then((m) => m.ShowtimesComponent),
      },
      {
        path: 'theaters',
        title: 'nav.theaters',
        data: { preload: true },
        loadComponent: () =>
          import('@features/client/theaters/theaters.component').then((m) => m.TheatersComponent),
      },
      {
        path: 'pricing',
        title: 'nav.pricing',
        loadComponent: () =>
          import('@features/client/pricing/pricing.component').then((m) => m.PricingComponent),
      },
      {
        path: 'news',
        title: 'nav.news',
        loadComponent: () =>
          import('@features/client/news/news.component').then((m) => m.NewsComponent),
      },
      {
        path: 'news/offer/:code',
        title: 'nav.news',
        loadComponent: () =>
          import('@features/client/news/offer-detail/offer-detail.component').then(
            (m) => m.OfferDetailComponent,
          ),
      },
      {
        path: 'news/:id',
        title: 'nav.news',
        loadComponent: () =>
          import('@features/client/news/news-detail/news-detail.component').then(
            (m) => m.NewsDetailComponent,
          ),
      },
      {
        path: 'profile',
        title: 'client.profile',
        canMatch: [AuthGuard],
        loadComponent: () =>
          import('@features/client/profile/profile.component').then((m) => m.ProfileComponent),
      },
      {
        path: 'favorites',
        title: 'client.favorites',
        loadComponent: () =>
          import('@features/client/favorites/favorites.component').then((m) => m.FavoritesComponent),
      },
      {
        path: 'movie/detail/:id',
        title: 'client.movieDetail',
        loadComponent: () =>
          import('@features/client/detail/detail.component').then((m) => m.DetailComponent),
      },
      {
        path: 'login',
        title: 'client.login',
        canMatch: [RedirectGuard],
        loadComponent: () =>
          import('@features/auth/auth.component').then((m) => m.AuthComponent),
      },
      {
        path: 'verify-email',
        loadComponent: () =>
          import('@features/auth/verify-email/verify-email.component').then(
            (m) => m.VerifyEmailComponent,
          ),
      },
      {
        path: 'forgot-password',
        title: 'Quên mật khẩu',
        loadComponent: () =>
          import('@features/auth/forgot-password/forgot-password.component').then(
            (m) => m.ForgotPasswordComponent,
          ),
      },
      {
        path: 'reset-password',
        title: 'Đặt lại mật khẩu',
        loadComponent: () =>
          import('@features/auth/reset-password/reset-password.component').then(
            (m) => m.ResetPasswordComponent,
          ),
      },
      {
        path: 'payment/vietqr',
        title: 'Thanh toán VietQR',
        canMatch: [AuthGuard],
        loadComponent: () =>
          import(
            '@features/client/reservation/components/vietqr-checkout/vietqr-checkout.component'
          ).then((m) => m.VietQrCheckoutComponent),
      },
      {
        path: 'reservation/:reservationId/:showtimeId',
        title: 'client.reservation',
        canMatch: [AuthGuard],
        canDeactivate: [canDeactivateReservation],
        loadComponent: () =>
          import('@features/client/reservation/reservation.component').then(
            (m) => m.ReservationComponent,
          ),
      },
      {
        path: 'paymentResult',
        title: 'client.paymentResult',
        loadComponent: () =>
          import(
            '@features/client/reservation/components/payment-result/payment-result.component'
          ).then((m) => m.PaymentResultComponent),
      },
    ],
  },
];
