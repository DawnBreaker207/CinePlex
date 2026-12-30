import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes } from '@core/models/common.model';
import { silent } from '@core/constants/http-context.tokens';

export interface CampaignDto {
  id: number;
  name: string;
  description: string | null;
  startsAt: string;
  endsAt: string;
  active: boolean;
  liveNow: boolean;
  perUserLimit: number;
  articleIds: number[];
  vouchers: { id: number; code: string; name: string; status: string }[];
}

export interface CampaignPayload {
  name: string;
  description?: string | null;
  startsAt: string;
  endsAt: string;
  active: boolean;
  perUserLimit: number;
}

export interface PricingRuleDto {
  id: number;
  name: string;
  dayOfWeek: number | null;
  startTime: string | null;
  endTime: string | null;
  specificDate: string | null;
  adjustKind: 'PERCENT' | 'FIXED';
  adjustValue: number;
  priority: number;
  active: boolean;
}

export interface PricingRulePayload {
  name: string;
  dayOfWeek: number | null;
  startTime: string | null;
  endTime: string | null;
  specificDate: string | null;
  adjustKind: 'PERCENT' | 'FIXED';
  adjustValue: number;
  priority: number;
  active: boolean;
}

export interface PricingQuoteDto {
  showtimeId: number;
  showDate: string;
  showTime: string;
  quotes: {
    seatType: string;
    basePrice: number;
    appliedRules: { ruleId: number; name: string; kind: string; value: number; delta: number }[];
    finalPrice: number;
  }[];
}

export interface PublicPricingMatrixRowDto {
  seatType: string;
  weekday2d: number;
  weekdayPrime2d: number;
  weekend2d: number;
  weekendPrime2d: number;
}

export interface PublicPricingMatrixDto {
  basePrices: Record<string, number>;
  activeRules: PricingRuleDto[];
  rows: PublicPricingMatrixRowDto[];
}

@Injectable({ providedIn: 'root' })
export class MerchandisingService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  listPublicCampaigns() {
    return this.http.get<ApiRes<CampaignDto[]>>(`${this.api}/campaigns`).pipe(map((r) => r.data ?? []));
  }
  getPublicBasePrices() {
    return this.http.get<ApiRes<Record<string, number>>>(`${this.api}/pricing`, { context: silent() }).pipe(map((r) => r.data ?? {}));
  }
  getPublicPricingMatrix() {
    return this.http.get<ApiRes<PublicPricingMatrixDto>>(`${this.api}/pricing/matrix`, { context: silent() }).pipe(map((r) => r.data));
  }
  listCampaigns() {
    return this.http.get<ApiRes<CampaignDto[]>>(`${this.api}/admin/campaigns`).pipe(map((r) => r.data ?? []));
  }
  createCampaign(payload: CampaignPayload) {
    return this.http.post<ApiRes<CampaignDto>>(`${this.api}/admin/campaigns`, payload).pipe(map((r) => r.data));
  }
  updateCampaign(id: number, payload: CampaignPayload) {
    return this.http.put<ApiRes<CampaignDto>>(`${this.api}/admin/campaigns/${id}`, payload).pipe(map((r) => r.data));
  }
  deleteCampaign(id: number) {
    return this.http.delete<ApiRes<void>>(`${this.api}/admin/campaigns/${id}`).pipe(map((r) => r.data));
  }
  attachVoucher(campaignId: number, voucherId: number) {
    return this.http.post<ApiRes<CampaignDto>>(`${this.api}/admin/campaigns/${campaignId}/vouchers/${voucherId}`, {}).pipe(map((r) => r.data));
  }
  attachArticle(campaignId: number, articleId: number) {
    return this.http.post<ApiRes<CampaignDto>>(`${this.api}/admin/campaigns/${campaignId}/articles/${articleId}`, {}).pipe(map((r) => r.data));
  }

  getBasePrices() {
    return this.http.get<ApiRes<Record<string, number>>>(`${this.api}/admin/pricing/base`).pipe(map((r) => r.data ?? {}));
  }
  updateBasePrices(prices: Record<string, number>) {
    return this.http.put<ApiRes<Record<string, number>>>(`${this.api}/admin/pricing/base`, { prices }).pipe(map((r) => r.data ?? {}));
  }
  listRules() {
    return this.http.get<ApiRes<PricingRuleDto[]>>(`${this.api}/admin/pricing/rules`).pipe(map((r) => r.data ?? []));
  }
  createRule(payload: PricingRulePayload) {
    return this.http.post<ApiRes<PricingRuleDto>>(`${this.api}/admin/pricing/rules`, payload).pipe(map((r) => r.data));
  }
  updateRule(id: number, payload: PricingRulePayload) {
    return this.http.put<ApiRes<PricingRuleDto>>(`${this.api}/admin/pricing/rules/${id}`, payload).pipe(map((r) => r.data));
  }
  deleteRule(id: number) {
    return this.http.delete<ApiRes<void>>(`${this.api}/admin/pricing/rules/${id}`).pipe(map((r) => r.data));
  }
  quoteShowtime(showtimeId: number) {
    const params = new HttpParams().set('showtimeId', String(showtimeId));
    return this.http.get<ApiRes<PricingQuoteDto>>(`${this.api}/pricing/quote`, { params }).pipe(map((r) => r.data));
  }
}
