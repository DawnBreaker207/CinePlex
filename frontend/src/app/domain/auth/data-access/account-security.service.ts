import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';
import { environment } from '@env/environment';

@Injectable({ providedIn: 'root' })
export class AccountSecurityApiService {
  private readonly http = inject(HttpClient);

  forgotPassword(email: string) {
    return this.http.post(`${getRuntimeConfig().apiUrl}/auth/forgot-password`, null, { params: { email } });
  }

  resetPassword(token: string, newPassword: string) {
    return this.http.post(`${getRuntimeConfig().apiUrl}/auth/reset-password`, { token, newPassword });
  }

  changePassword(payload: { currentPassword: string; newPassword: string; confirmPassword?: string }) {
    return this.http.put<ApiRes<string>>(`${environment.apiUrl}/auth/password`, payload);
  }

  getNotificationPreferences<T>() {
    return this.http.get<ApiRes<T>>(`${environment.apiUrl}/user/me/notification-preferences`);
  }

  updateNotificationPreferences<T>(prefs: T) {
    return this.http.put<ApiRes<T>>(`${environment.apiUrl}/user/me/notification-preferences`, prefs);
  }

  getPaymentTransactions<T>() {
    return this.http.get<ApiRes<T[]>>(`${environment.apiUrl}/payment/me/transactions`);
  }

  deleteAccount(password: string) {
    return this.http.delete<ApiRes<string>>(`${environment.apiUrl}/user/me`, { body: { password } });
  }
}
