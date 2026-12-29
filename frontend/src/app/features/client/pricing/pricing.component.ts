import { Component, ChangeDetectionStrategy, computed, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { NzIconModule } from 'ng-zorro-antd/icon';
import {
  MerchandisingService,
  PricingRuleDto,
  PublicPricingMatrixDto,
  PublicPricingMatrixRowDto,
} from '@domain/merchandising/data-access/merchandising.service';

type PricingSource = 'live' | 'cached' | 'fallback';

const PRICING_CACHE_KEY = 'cineplex_pricing_matrix_v1';

const FALLBACK_MATRIX: PublicPricingMatrixDto = {
  basePrices: {
    NORMAL: 75000,
    VIP: 110000,
    COUPLE: 180000,
    WHEELCHAIR: 75000,
  },
  activeRules: [
    {
      id: 1,
      name: 'Happy Tuesday (-15%)',
      dayOfWeek: 2,
      startTime: null,
      endTime: null,
      specificDate: null,
      adjustKind: 'PERCENT',
      adjustValue: -15,
      priority: 10,
      active: true,
    },
    {
      id: 2,
      name: 'Phụ thu Thứ 7 (+15.000 đ)',
      dayOfWeek: 6,
      startTime: null,
      endTime: null,
      specificDate: null,
      adjustKind: 'FIXED',
      adjustValue: 15000,
      priority: 20,
      active: true,
    },
    {
      id: 3,
      name: 'Giờ vàng 18h-22h (+10.000 đ)',
      dayOfWeek: null,
      startTime: '18:00:00',
      endTime: '22:00:00',
      specificDate: null,
      adjustKind: 'FIXED',
      adjustValue: 10000,
      priority: 30,
      active: true,
    },
  ],
  rows: [
    { seatType: 'NORMAL', weekday2d: 75000, weekdayPrime2d: 85000, weekend2d: 90000, weekendPrime2d: 100000 },
    { seatType: 'VIP', weekday2d: 110000, weekdayPrime2d: 120000, weekend2d: 125000, weekendPrime2d: 135000 },
    { seatType: 'COUPLE', weekday2d: 180000, weekdayPrime2d: 190000, weekend2d: 195000, weekendPrime2d: 205000 },
  ],
};

const SEAT_LABELS: Record<string, { label: string; desc: string; dotClass: string }> = {
  NORMAL: { label: 'Ghế Thường', desc: 'Ghế tiêu chuẩn tầm nhìn trung tâm', dotClass: 'bg-slate-500' },
  VIP: { label: 'Ghế VIP', desc: 'Ghế bọc da rộng rãi, vị trí đẹp nhất rạp', dotClass: 'bg-amber-500' },
  COUPLE: { label: 'Ghế Đôi (Couple)', desc: 'Ghế đôi riêng tư dành cho 2 người', dotClass: 'bg-purple-600' },
  WHEELCHAIR: { label: 'Ghế Xe Lăn', desc: 'Khu vực tiếp cận thuận tiện', dotClass: 'bg-emerald-600' },
};

const DOW_LABELS: Record<number, string> = {
  1: 'Thứ 2',
  2: 'Thứ 3',
  3: 'Thứ 4',
  4: 'Thứ 5',
  5: 'Thứ 6',
  6: 'Thứ 7',
  7: 'Chủ nhật',
};

@Component({
  selector: 'app-pricing',
  imports: [RouterLink, TranslatePipe, NzIconModule, CurrencyPipe],
  templateUrl: './pricing.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PricingComponent implements OnInit {
  private readonly merchandising = inject(MerchandisingService);

  readonly pricingSource = signal<PricingSource>('fallback');
  readonly matrixRows = signal<PublicPricingMatrixRowDto[]>(FALLBACK_MATRIX.rows);
  readonly activeRules = signal<PricingRuleDto[]>(FALLBACK_MATRIX.activeRules);
  readonly liveBasePrices = signal<{ key: string; label: string; price: number }[]>(
    this.toBasePriceCards(FALLBACK_MATRIX.basePrices),
  );
  readonly isUsingBackup = computed(() => this.pricingSource() !== 'live');

  ngOnInit(): void {
    this.merchandising.getPublicPricingMatrix().subscribe({
      next: (dto) => {
        if (dto && dto.rows?.length > 0) {
          this.applyDto(dto, 'live');
          this.saveCache(dto);
        } else {
          this.loadBackup();
        }
      },
      error: () => this.loadBackup(),
    });
  }

  seatMeta(seatType: string) {
    return (
      SEAT_LABELS[seatType] ?? {
        label: seatType,
        desc: '',
        dotClass: 'bg-slate-500',
      }
    );
  }

  formatRuleScope(rule: PricingRuleDto): string {
    const parts: string[] = [];
    if (rule.specificDate) {
      parts.push(rule.specificDate);
    } else if (rule.dayOfWeek) {
      parts.push(DOW_LABELS[rule.dayOfWeek] ?? `Thứ ${rule.dayOfWeek}`);
    } else {
      parts.push('Mỗi ngày');
    }
    if (rule.startTime && rule.endTime) {
      parts.push(`${rule.startTime.slice(0, 5)}–${rule.endTime.slice(0, 5)}`);
    }
    return parts.join(' · ');
  }

  formatRuleDelta(rule: PricingRuleDto): string {
    const sign = rule.adjustValue >= 0 ? '+' : '';
    if (rule.adjustKind === 'PERCENT') {
      return `${sign}${rule.adjustValue}%`;
    }
    return `${sign}${Math.round(rule.adjustValue).toLocaleString('vi-VN')} đ`;
  }

  private applyDto(dto: PublicPricingMatrixDto, source: PricingSource): void {
    this.pricingSource.set(source);
    this.matrixRows.set(dto.rows ?? FALLBACK_MATRIX.rows);
    this.activeRules.set(dto.activeRules ?? []);
    this.liveBasePrices.set(this.toBasePriceCards(dto.basePrices ?? FALLBACK_MATRIX.basePrices));
  }

  private loadBackup(): void {
    try {
      const raw = typeof localStorage !== 'undefined' ? localStorage.getItem(PRICING_CACHE_KEY) : null;
      if (raw) {
        const parsed = JSON.parse(raw) as PublicPricingMatrixDto;
        if (parsed?.rows?.length > 0) {
          this.applyDto(parsed, 'cached');
          return;
        }
      }
    } catch {
      // Ignore malformed localStorage cache and fall back to static matrix.
    }
    this.applyDto(FALLBACK_MATRIX, 'fallback');
  }

  private saveCache(dto: PublicPricingMatrixDto): void {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(PRICING_CACHE_KEY, JSON.stringify(dto));
      }
    } catch {
      // Ignore quota/private-mode storage errors.
    }
  }

  private toBasePriceCards(map: Record<string, number>) {
    return Object.entries(map).map(([key, price]) => ({
      key,
      label: SEAT_LABELS[key]?.label ?? key,
      price,
    }));
  }
}
