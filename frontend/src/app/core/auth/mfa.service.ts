import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';

export interface MfaStatus {
  enabled: boolean;
  enforceAdmins: boolean;
}

export interface MfaSetupPayload {
  secret: string;
  otpAuthUri: string;
}

@Injectable({ providedIn: 'root' })
export class MfaService {
  private readonly http = inject(HttpClient);
  private get baseUrl(): string {
    return `${getRuntimeConfig().apiUrl}/auth/mfa`;
  }

  getStatus(): Observable<MfaStatus> {
    return this.http.get<ApiRes<MfaStatus>>(`${this.baseUrl}/status`).pipe(map((r) => r.data));
  }

  setup(): Observable<MfaSetupPayload> {
    return this.http.post<ApiRes<MfaSetupPayload>>(`${this.baseUrl}/setup`, {}).pipe(map((r) => r.data));
  }

  enable(code: string): Observable<string[]> {
    return this.http
      .post<ApiRes<{ backupCodes: string[] }>>(`${this.baseUrl}/enable`, { code })
      .pipe(map((r) => r.data.backupCodes));
  }

  disable(code: string): Observable<string> {
    return this.http.post<ApiRes<string>>(`${this.baseUrl}/disable`, { code }).pipe(map((r) => r.data));
  }

  regenerateBackupCodes(code: string): Observable<string[]> {
    return this.http
      .post<ApiRes<{ backupCodes: string[] }>>(`${this.baseUrl}/backup-codes/regenerate`, { code })
      .pipe(map((r) => r.data.backupCodes));
  }
}
