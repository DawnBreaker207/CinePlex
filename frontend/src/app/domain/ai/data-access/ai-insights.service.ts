import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';

@Injectable({ providedIn: 'root' })
export class AiInsightsApiService {
  private readonly http = inject(HttpClient);

  getFlags<T>() {
    const base = getRuntimeConfig().apiUrl;
    const params = new HttpParams().set('size', '20');
    return this.http.get<ApiRes<T>>(`${base}/ai/flags`, { params });
  }

  getSegments<T>(k = 4) {
    const base = getRuntimeConfig().apiUrl;
    const params = new HttpParams().set('k', k.toString());
    return this.http.get<ApiRes<T>>(`${base}/ai/analytics/segments`, { params });
  }

  getInsights<T>() {
    const base = getRuntimeConfig().apiUrl;
    return this.http.get<ApiRes<T>>(`${base}/ai/insights`);
  }

  getForecast<T>(days = 14) {
    const base = getRuntimeConfig().apiUrl;
    const params = new HttpParams().set('days', days.toString());
    return this.http.get<ApiRes<T>>(`${base}/ai/forecast/revenue`, { params });
  }
}
