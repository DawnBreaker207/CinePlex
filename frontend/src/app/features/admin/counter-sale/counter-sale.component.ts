import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { LucideAngularModule } from 'lucide-angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ToastService } from '@core/services/ui/toast.service';
import { TheaterService } from '@domain/theater/data-access/theater.service';
import { Theater } from '@domain/theater/models/theater.model';
import { buildPosDates } from './counter-sale.helpers';
import { PosTicketsTabComponent } from './tabs/pos-tickets-tab.component';
import { PosComboTabComponent } from './tabs/pos-combo-tab.component';
import { PosPickupTabComponent } from './tabs/pos-pickup-tab.component';
import { PosDaySummaryTabComponent } from './tabs/pos-day-summary-tab.component';
import { CheckInComponent } from '../check-in/check-in.component';

type PosTabId = 'tickets' | 'combo' | 'pickup' | 'checkin' | 'day';

@Component({
  selector: 'app-counter-sale',
  imports: [
    FormsModule,
    NzSelectModule,
    LucideAngularModule,
    TranslatePipe,
    PosTicketsTabComponent,
    PosComboTabComponent,
    PosPickupTabComponent,
    PosDaySummaryTabComponent,
    CheckInComponent,
  ],
  templateUrl: './counter-sale.component.html',
  styleUrls: ['./counter-sale.component.css'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CounterSaleComponent implements OnInit {
  private theaterService = inject(TheaterService);
  private toast = inject(ToastService);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  readonly tabs: { id: PosTabId; icon: string; label: string }[] = [
    { id: 'tickets', icon: 'shopping-cart', label: 'pos.tab.tickets' },
    { id: 'combo', icon: 'gift', label: 'pos.tab.combo' },
    { id: 'pickup', icon: 'inbox', label: 'pos.tab.pickup' },
    { id: 'checkin', icon: 'scan-line', label: 'pos.tab.checkin' },
    { id: 'day', icon: 'dollar-sign', label: 'pos.tab.day' },
  ];

  readonly activeTab = signal<PosTabId>('tickets');
  readonly theaters = signal<Theater[]>([]);
  readonly selectedTheaterId = signal<number | null>(null);
  readonly selectedDate = signal<string>('');
  availableDates: { label: string; date: string }[] = [];

  ngOnInit(): void {
    const initialTab = this.route.snapshot.queryParamMap.get('tab');
    if (
      initialTab === 'combo' ||
      initialTab === 'pickup' ||
      initialTab === 'checkin' ||
      initialTab === 'day'
    ) {
      this.activeTab.set(initialTab);
    }
    this.availableDates = buildPosDates(
      this.translate.instant('pos.today'),
      this.translate.instant('pos.tomorrow'),
    );
    this.selectedDate.set(this.availableDates[0].date);
    this.loadTheaters();
  }

  setActiveTab(tab: PosTabId): void {
    this.activeTab.set(tab);
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: tab === 'tickets' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  private loadTheaters(): void {
    this.theaterService
      .getTheaters()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          const list = res.content || [];
          this.theaters.set(list);
          if (list.length > 0) {
            this.selectedTheaterId.set(list[0].id);
          }
        },
        error: () => {
          this.toast.createNotification({
            type: 'error',
            title: this.translate.instant('pos.errLoadTheatersTitle'),
            message: this.translate.instant('pos.errLoadTheatersMsg'),
          });
        },
      });
  }

  onTheaterChange(theaterId: number): void {
    this.selectedTheaterId.set(theaterId);
  }

  onDateChange(date: string): void {
    this.selectedDate.set(date);
  }
}
