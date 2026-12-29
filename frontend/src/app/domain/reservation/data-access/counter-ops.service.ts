import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';
import { Reservation } from '@domain/reservation/models/reservation.model';

export interface AdminComboDto {
  id: number;
  code: string;
  name: string;
  description: string | null;
  price: number;
  sortOrder: number;
  isActive: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface AdminComboPayload {
  code: string;
  name: string;
  description?: string | null;
  price: number;
  sortOrder: number;
  isActive: boolean;
}

export interface CounterComboOrderPayload {
  items: { comboId: number; quantity: number }[];
  payMethod: string;
  customerName?: string;
  reservationCode?: string;
}

export interface ComboOrderDto {
  orderCode: string;
  reservationCode: string | null;
  soldChannel: 'ONLINE' | 'COUNTER';
  status: 'CONFIRMED' | 'COLLECTED';
  payMethod: string | null;
  customerName: string | null;
  totalAmount: number;
  collectedAt: string | null;
  createdAt: string;
  items: {
    comboId: number;
    code: string;
    name: string;
    quantity: number;
    unitPrice: number;
    subtotal: number;
  }[];
}

export interface BoxOfficeDayDto {
  date: string;
  counterTicketOrders: number;
  counterTicketRevenue: number;
  onlineOrdersCollected: number;
  counterComboOrders: number;
  counterComboRevenue: number;
  totalCounterRevenue: number;
  recentEntries: {
    type: 'TICKET' | 'COMBO';
    code: string;
    customerName: string | null;
    status: string;
    amount: number;
    timestamp: string;
  }[];
}

@Injectable({
  providedIn: 'root',
})
export class CounterOpsService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  listAdminCombos() {
    return this.http
      .get<ApiRes<AdminComboDto[]>>(`${this.api}/admin/combos`)
      .pipe(map((res) => res.data ?? []));
  }

  createCombo(payload: AdminComboPayload) {
    return this.http
      .post<ApiRes<AdminComboDto>>(`${this.api}/admin/combos`, payload)
      .pipe(map((res) => res.data));
  }

  updateCombo(id: number, payload: AdminComboPayload) {
    return this.http
      .put<ApiRes<AdminComboDto>>(`${this.api}/admin/combos/${id}`, payload)
      .pipe(map((res) => res.data));
  }

  updateComboStatus(id: number, active: boolean) {
    const params = new HttpParams().set('active', String(active));
    return this.http
      .patch<ApiRes<AdminComboDto>>(`${this.api}/admin/combos/${id}/status`, null, { params })
      .pipe(map((res) => res.data));
  }

  sellComboAtCounter(payload: CounterComboOrderPayload) {
    return this.http
      .post<ApiRes<ComboOrderDto>>(`${this.api}/staff/combo-orders`, payload)
      .pipe(map((res) => res.data));
  }

  listPendingComboOrders(query?: string) {
    let params = new HttpParams();
    if (query?.trim()) {
      params = params.set('q', query.trim());
    }
    return this.http
      .get<ApiRes<ComboOrderDto[]>>(`${this.api}/staff/combo-orders/pending`, { params })
      .pipe(map((res) => res.data ?? []));
  }

  collectComboOrder(orderCode: string) {
    return this.http
      .post<ApiRes<ComboOrderDto>>(
        `${this.api}/staff/combo-orders/${encodeURIComponent(orderCode)}/collect`,
        {},
      )
      .pipe(map((res) => res.data));
  }

  lookupOrder(code: string) {
    const params = new HttpParams().set('code', code.trim());
    return this.http
      .get<ApiRes<Reservation>>(`${this.api}/staff/orders/lookup`, { params })
      .pipe(map((res) => res.data));
  }

  collectTickets(reservationCode: string) {
    return this.http
      .post<ApiRes<Reservation>>(
        `${this.api}/reservation/${encodeURIComponent(reservationCode)}/collect`,
        {},
      )
      .pipe(map((res) => res.data));
  }

  getBoxOfficeDay(date?: string) {
    let params = new HttpParams();
    if (date) {
      params = params.set('date', date);
    }
    return this.http
      .get<ApiRes<BoxOfficeDayDto>>(`${this.api}/staff/boxoffice/day`, { params })
      .pipe(map((res) => res.data));
  }
}
