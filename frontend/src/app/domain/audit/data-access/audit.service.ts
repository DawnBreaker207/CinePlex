import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { catchError, map, Observable, throwError } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes, ResponsePage } from '@core/models/common.model';
import { AuditCursorPage, AuditFilter, AuditLog } from '@domain/audit/models/audit.model';

@Injectable({
  providedIn: 'root',
})
export class AuditService {
  URL = `${environment.apiUrl}/audit-logs`;
  private http = inject(HttpClient);

  search(filter: AuditFilter) {
    let params = new HttpParams();
    Object.entries(filter).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    });
    return this.http
      .get<ApiRes<ResponsePage<AuditLog[]>>>(this.URL, { params })
      .pipe(
        map((res) => res.data),
        catchError(this.handleError<ResponsePage<AuditLog[]>>('audit logs')),
      );
  }

  searchCursor(filter: AuditFilter, beforeId?: number | null, size = 20) {
    let params = new HttpParams().set('size', String(size));
    if (beforeId != null && beforeId > 0) {
      params = params.set('beforeId', String(beforeId));
    }
    (['action', 'entity', 'userId', 'status', 'from', 'to'] as const).forEach((key) => {
      const value = filter[key];
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    });
    return this.http
      .get<ApiRes<AuditCursorPage>>(`${this.URL}/cursor`, { params })
      .pipe(
        map((res) => res.data),
        catchError(this.handleError<AuditCursorPage>('audit logs cursor')),
      );
  }

  private handleError<T>(_operation = 'operation') {
    return (error: unknown): Observable<T> => {
      return throwError(() => error);
    };
  }
}
