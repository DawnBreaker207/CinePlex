import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { getRuntimeConfig } from '@core/config/runtime-config';

@Injectable({
  providedIn: 'root',
})
export class ReportService {
  private readonly http = inject(HttpClient);
  private get URL(): string {
    return `${getRuntimeConfig().apiUrl}/report`;
  }

  downloadReport(type: string, from?: string, to?: string) {
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get(`${this.URL}/export/${type}`, {
      params,
      responseType: 'blob',
    });
  }
}
