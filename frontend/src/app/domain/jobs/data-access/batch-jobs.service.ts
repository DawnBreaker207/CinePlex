import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { ApiRes } from '@core/models/common.model';
import { environment } from '@env/environment';
import { map } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class BatchJobsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/admin/jobs`;

  list<T>() {
    return this.http.get<ApiRes<T[]>>(this.baseUrl).pipe(map((res) => res.data ?? []));
  }

  run<T>(name: string) {
    return this.http.post<ApiRes<T>>(`${this.baseUrl}/${name}/run`, {});
  }
}
