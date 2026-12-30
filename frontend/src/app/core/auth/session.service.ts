import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';

export interface ActiveSession {
  id: number;
  userAgent: string | null;
  ipAddress: string | null;
  createdAt: string | null;
  lastUsedAt: string | null;
  expiryDate: string;
  current: boolean;
}

@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/auth/sessions`;

  list(): Observable<ActiveSession[]> {
    return this.http.get<ApiRes<ActiveSession[]>>(this.baseUrl).pipe(map((res) => res.data ?? []));
  }

  revoke(id: number): Observable<void> {
    return this.http.delete<ApiRes<string>>(`${this.baseUrl}/${id}`).pipe(map(() => undefined));
  }
}
