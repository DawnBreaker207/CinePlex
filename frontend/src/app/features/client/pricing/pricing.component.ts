import { Component, ChangeDetectionStrategy, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { MerchandisingService } from '@domain/merchandising/data-access/merchandising.service';

interface PriceRow {
  type: string;
  day2d: number;
  day3d: number;
  end2d: number;
  end3d: number;
}

@Component({
  selector: 'app-pricing',
  imports: [RouterLink, TranslatePipe, NzIconModule, CurrencyPipe],
  templateUrl: './pricing.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PricingComponent implements OnInit {
  private readonly merchandising = inject(MerchandisingService);
  readonly liveBasePrices = signal<{ key: string; label: string; price: number }[]>([]);

  private readonly seatLabels: Record<string, string> = {
    NORMAL: 'Ghế thường',
    VIP: 'Ghế VIP',
    COUPLE: 'Ghế đôi',
    WHEELCHAIR: 'Ghế xe lăn',
  };

  readonly rows: PriceRow[] = [
    { type: 'pricing.standard', day2d: 75000, day3d: 110000, end2d: 95000, end3d: 135000 },
    { type: 'pricing.vip', day2d: 90000, day3d: 130000, end2d: 115000, end3d: 155000 },
    { type: 'pricing.couple', day2d: 160000, day3d: 230000, end2d: 200000, end3d: 270000 },
  ];

  ngOnInit(): void {
    this.merchandising.getPublicBasePrices().subscribe({
      next: (map) =>
        this.liveBasePrices.set(
          Object.entries(map).map(([key, price]) => ({
            key,
            label: this.seatLabels[key] ?? key,
            price,
          })),
        ),
      error: () => this.liveBasePrices.set([]),
    });
  }
}
