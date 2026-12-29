import { inject, Injectable, Injector } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ToastService } from '@core/services/toast/toast.service';
import { TranslateService } from '@ngx-translate/core';

@Injectable({
  providedIn: 'root',
})
export class GlobalErrorService {
  private toast = inject(ToastService);
  private injector = inject(Injector);

  readonly RETRY_CONFIG = {
    maxRetries: 3,
    retryableStatus: [429, 503],
    baseDelayMs: 1000,
  };

  private lastNetworkErrorTime = 0;

  handleError(err: HttpErrorResponse, skipNotification: boolean = false) {
    if (skipNotification) return;

    // Throttle status 0 (network/offline errors) so they don't spam multiple toasts on page load
    if (err.status === 0) {
      const now = Date.now();
      if (now - this.lastNetworkErrorTime < 6000) {
        return;
      }
      this.lastNetworkErrorTime = now;
    }

    const { title, message, type } = this.parseError(err);
    const requestId =
      err.headers?.get('x-request-id') ||
      err.headers?.get('x-correlation-id') ||
      (typeof err.error?.requestId === 'string' ? err.error.requestId : undefined);
    this.toast.createNotification({
      type: type as 'error' | 'warning',
      title,
      message,
      requestId,
    });
  }

  shouldRetry(status: number) {
    return this.RETRY_CONFIG.retryableStatus.includes(status);
  }

  getRetryDelay(retryCount: number) {
    return Math.pow(2, retryCount) * this.RETRY_CONFIG.baseDelayMs;
  }

  private parseError(error: HttpErrorResponse) {
    const translate = this.injector.get(TranslateService);
    const t = (key: string, fallback: string = '') => {
      const val = translate.instant(key);
      return val && val !== key ? val : fallback;
    };
    const status = error.status;
    let type = 'error';
    let title = `${t('error.title', 'Lỗi')} ${status}`;
    const serverMessage = error.error?.message;
    let message = serverMessage || error.message || t('error.unknown', 'Đã xảy ra lỗi không xác định.');

    switch (status) {
      case 0:
        type = 'warning';
        title = t('error.networkError', 'Mất kết nối máy chủ');
        message = t(
          'error.networkErrorMsg',
          'Không thể kết nối tới máy chủ backend. Vui lòng kiểm tra lại dịch vụ hoặc đường truyền.',
        );
        break;
      case 400:
        if (error.error?.code === 'RESERVATION_PAST_SHOWTIME') {
          title = t('reservation.pastShowtimeTitle', 'Suất chiếu đã qua');
          message = t(
            'reservation.pastShowtimeMsg',
            'Suất chiếu này đã bắt đầu hoặc kết thúc. Vui lòng chọn suất chiếu khác.',
          );
        } else if (error.error?.code === 'RESERVATION_NOT_ENOUGH_SEATS') {
          title = t('reservation.notEnoughSeatsTitle', 'Không đủ ghế trống');
          message =
            serverMessage ||
            t('reservation.notEnoughSeatsMsg', 'Số ghế trống không đủ cho yêu cầu của bạn.');
        } else {
          title = `${status}: ${t('error.badRequest')}`;
          if (!serverMessage) message = t('error.badRequestMsg');
        }
        break;
      case 401:
        if (error.error?.code === 'INVALID_CREDENTIALS') {
          title = t('auth.loginFailed', 'Đăng nhập thất bại');
          message = t('auth.invalidCredentials', 'Sai email/tên đăng nhập hoặc mật khẩu.');
        } else {
          title = `${status}: ${t('error.unauthorized')}`;
          if (!serverMessage) message = t('error.unauthorizedMsg');
        }
        break;
      case 403:
        type = 'warning';
        title = `${status}: ${t('error.forbidden')}`;
        if (!serverMessage) message = t('error.forbiddenMsg');
        break;
      case 404:
        title = `${status}: ${t('error.notFound')}`;
        if (!serverMessage) message = t('error.notFoundMsg');
        break;
      case 429:
        type = 'warning';
        title = `${status}: ${t('error.tooManyRequests')}`;
        if (!serverMessage) message = t('error.tooManyRequestsMsg');
        break;
      case 500:
        title = `${status}: ${t('error.serverError')}`;
        if (!serverMessage) message = t('error.serverErrorMsg');
        break;
      case 503:
        type = 'warning';
        title = `${status}: ${t('error.serviceUnavailable')}`;
        if (!serverMessage) message = t('error.serviceUnavailableMsg');
        break;
      default:
        title = `${t('error.title')} ${status}`;
        break;
    }
    return { type, title, message };
  }
}
