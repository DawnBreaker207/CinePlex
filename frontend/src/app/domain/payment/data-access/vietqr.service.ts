import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';

@Injectable({ providedIn: 'root' })
export class VietQrApiService {
  private readonly http = inject(HttpClient);

  createQr(txnRef: string, amount: number) {
    const base = getRuntimeConfig().apiUrl;
    return this.http.get<ApiRes<{ payload: string; qrDataUrl: string }>>(`${base}/payment/vietqr/qr`, {
      params: { txnRef, amount: String(amount) },
    });
  }

  recheck(reservationId: string) {
    const base = getRuntimeConfig().apiUrl;
    return this.http.post<ApiRes<string>>(
      `${base}/payment/re-check/VIETQR/${encodeURIComponent(reservationId)}`,
      {},
    );
  }
}
