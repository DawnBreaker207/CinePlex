import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';

@Injectable({ providedIn: 'root' })
export class AiInsightsApiService {
  private readonly http = inject(HttpClient);

  getFlags<T>() {
    const base = getRuntimeConfig().apiUrl;
    return this.http.get<ApiRes<T>>(`${base}/ai/flags`);
  }

  getSegments<T>() {
    const base = getRuntimeConfig().apiUrl;
    return this.http.get<ApiRes<T>>(`${base}/ai/analytics/segments`);
  }
}
